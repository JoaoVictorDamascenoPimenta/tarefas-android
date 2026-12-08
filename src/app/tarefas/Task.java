package app.tarefas;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.format.DateUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.TimeZone;

/**
 * Uma tarefa, e a lista de tarefas gravada nas SharedPreferences (em JSON).
 * A tela, o widget e os alarmes usam a mesma lista em memória.
 */
final class Task implements Comparable<Task> {
    int id;
    String text;
    boolean done;
    long when;        // data e hora marcadas, em ms; 0 = sem data
    int alert = -1;   // avisar quantos minutos antes; -1 = sem aviso
    boolean notified; // o aviso já foi mostrado
    String sound;     // som do aviso: endereço (content://) de um arquivo do celular; null = som padrão
    String soundName; // nome do arquivo de som, para mostrar

    private static ArrayList<Task> all;
    /** Muda a cada gravação: a tela compara para saber se algo mudou fora dela. */
    static int version;

    /** A lista, lida do disco na primeira vez. */
    static ArrayList<Task> all(Context c) {
        if (all == null) all = load(prefs(c));
        return all;
    }

    static Task find(Context c, int id) {
        for (Task t : all(c)) if (t.id == id) return t;
        return null;
    }

    static int nextId(Context c) {
        int max = 0;
        for (Task t : all(c)) max = Math.max(max, t.id);
        return max + 1;
    }

    /** Ordena (com data primeiro, da mais próxima), grava e atualiza o widget e o próximo alarme. */
    static void save(Context c) {
        ArrayList<Task> list = all(c);
        Collections.sort(list); // ordenação estável: as sem data ficam na ordem em que foram criadas
        JSONArray a = new JSONArray();
        try {
            for (Task t : list) {
                a.put(new JSONObject().put("i", t.id).put("t", t.text).put("d", t.done)
                        .put("w", t.when).put("a", t.alert).put("n", t.notified)
                        .put("s", t.sound).put("sn", t.soundName)); // null: a chave fica de fora
            }
        } catch (JSONException e) {
            return; // não acontece com esses tipos; se acontecer, melhor não gravar nada pela metade
        }
        prefs(c).edit().putString("dados", a.toString()).apply();
        version++;
        Widget.update(c);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("tarefas", Context.MODE_PRIVATE);
    }

    private static ArrayList<Task> load(SharedPreferences p) {
        ArrayList<Task> list = new ArrayList<>();
        String json = p.getString("dados", null);
        if (json == null) {
            // Versão 1: uma tarefa por linha em "lista" ("0texto" ou "1texto").
            // Converte e deixa o original onde está, como cópia de segurança.
            for (String line : p.getString("lista", "").split("\n")) {
                if (line.length() > 1 && (line.charAt(0) == '0' || line.charAt(0) == '1')) {
                    Task t = new Task();
                    t.id = list.size() + 1;
                    t.text = line.substring(1);
                    t.done = line.charAt(0) == '1';
                    list.add(t);
                }
            }
            return list;
        }
        try {
            JSONArray a = new JSONArray(json);
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k);
                Task t = new Task();
                t.id = o.getInt("i");
                t.text = o.getString("t");
                t.done = o.optBoolean("d");
                t.when = o.optLong("w");
                t.alert = o.optInt("a", -1);
                t.notified = o.optBoolean("n");
                t.sound = o.optString("s", null);
                t.soundName = o.optString("sn", null);
                list.add(t);
            }
        } catch (JSONException e) {
            // dado inválido: fica com o que deu para ler
        }
        return list;
    }

    @Override
    public int compareTo(Task o) {
        return Long.compare(key(), o.key());
    }

    private long key() {
        return when == 0 ? Long.MAX_VALUE : when;
    }

    /** "hoje 15:30", "amanhã 09:00", "sex. 18:00" (nesta semana) ou "25/12 10:00". */
    static String label(Context c, long when, long now) {
        long days = day(when) - day(now);
        String date = days == 0 ? "hoje" : days == 1 ? "amanhã" : days == -1 ? "ontem"
                : days > 1 && days < 7
                ? DateUtils.formatDateTime(c, when, DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_WEEKDAY)
                : DateUtils.formatDateTime(c, when, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_NUMERIC_DATE);
        return date + " " + DateUtils.formatDateTime(c, when, DateUtils.FORMAT_SHOW_TIME);
    }

    /** Tempo como no cronômetro do Android ("04:05", "1:04:05"), com os dias à frente: "2d 1:04:05". */
    static String duration(long ms) {
        long s = ms / 1000;
        StringBuilder b = new StringBuilder();
        if (s >= 86400) b.append(s / 86400).append("d ");
        if (s >= 3600) b.append(s / 3600 % 24).append(':');
        two(b, s / 60 % 60).append(':');
        return two(b, s % 60).toString();
    }

    private static StringBuilder two(StringBuilder b, long v) {
        return b.append(v < 10 ? "0" : "").append(v);
    }

    /** Número do dia no fuso local (para saber se é hoje, amanhã...). */
    static long day(long ms) {
        return (ms + TimeZone.getDefault().getOffset(ms)) / DateUtils.DAY_IN_MILLIS;
    }

    /** Primeiro segundo do dia seguinte. */
    static long nextMidnight(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 1);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
