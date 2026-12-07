package app.tarefas;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.util.HashSet;

/**
 * O widget "Próxima tarefa" e também o despertador do app. Um único alarme exato acorda
 * este receptor na hora do próximo aviso (ou quando o widget precisa mudar); ele mostra
 * os avisos que venceram, atualiza o widget e marca o alarme seguinte.
 * Roda também quando o celular liga, o app é atualizado ou a hora/fuso do celular muda.
 */
public class Widget extends AppWidgetProvider {
    static final String CHANNEL = "lembretes";
    private static final String DONE = "app.tarefas.CONCLUIR";

    @Override
    public void onReceive(Context c, Intent i) {
        if (DONE.equals(i.getAction())) { // botão "Concluir" do aviso
            int id = i.getIntExtra("id", 0);
            Task t = Task.find(c, id);
            if (t != null) t.done = true;
            c.getSystemService(NotificationManager.class).cancel(id);
        }
        remind(c);
        Task.save(c); // grava, atualiza o widget e marca o próximo alarme
    }

    /** Mostra o aviso de cada tarefa pendente cuja hora de avisar já chegou. */
    private static void remind(Context c) {
        long now = System.currentTimeMillis();
        for (Task t : Task.all(c)) {
            if (t.done || t.when == 0 || t.alert < 0 || t.notified || alertAt(t) > now) continue;
            t.notified = true;
            String channel = CHANNEL;
            if (t.sound != null && readable(c, t.sound)) channel = soundChannel(c, t);
            else channel(c); // som padrão (ou o arquivo escolhido sumiu)
            PendingIntent done = PendingIntent.getBroadcast(c, t.id,
                    new Intent(c, Widget.class).setAction(DONE).putExtra("id", t.id),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(c, channel)
                    .setSmallIcon(R.drawable.ic_notif)
                    .setColor(0xFF1E88E5)
                    .setContentTitle(t.text)
                    .setContentText("Marcada para " + Task.label(c, t.when, now))
                    .setWhen(t.when) // o relógio do aviso conta até a hora marcada
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setCategory(Notification.CATEGORY_REMINDER)
                    .setContentIntent(open(c))
                    .setAutoCancel(true)
                    .addAction(new Notification.Action.Builder((Icon) null, "Concluir", done).build())
                    .build();
            c.getSystemService(NotificationManager.class).notify(t.id, n);
        }
    }

    private static long alertAt(Task t) {
        return t.when - t.alert * 60000L;
    }

    /** Canal dos avisos: som e vibração padrão do celular, e aparece no topo da tela. */
    static void channel(Context c) {
        c.getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Lembretes", NotificationManager.IMPORTANCE_HIGH));
    }

    /**
     * Canal com o som escolhido para a tarefa: do Android 8 em diante o som é do canal, não do aviso,
     * então cada arquivo de som tem o seu canal (todos aparecem nas configurações de notificação do app).
     * Toca como um despertador: no volume de alarme, mesmo com o celular no modo vibrar.
     */
    private static String soundChannel(Context c, Task t) {
        String id = soundId(t.sound);
        NotificationChannel ch = new NotificationChannel(id, "Alarme: " + t.soundName,
                NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(Uri.parse(t.sound), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build());
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
        return id;
    }

    private static String soundId(String sound) {
        return "alarme" + Integer.toHexString(sound.hashCode());
    }

    /** O arquivo de som ainda existe e o app ainda pode lê-lo? */
    private static boolean readable(Context c, String sound) {
        try {
            c.getContentResolver().openFileDescriptor(Uri.parse(sound), "r").close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Apaga os canais e larga a permissão de ler os sons que nenhuma tarefa usa mais. */
    static void cleanSounds(Context c) {
        HashSet<String> used = new HashSet<>(), ids = new HashSet<>();
        for (Task t : Task.all(c)) {
            if (t.sound != null && used.add(t.sound)) ids.add(soundId(t.sound));
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        for (NotificationChannel ch : nm.getNotificationChannels()) {
            if (!ch.getId().equals(CHANNEL) && !ids.contains(ch.getId())) nm.deleteNotificationChannel(ch.getId());
        }
        ContentResolver cr = c.getContentResolver();
        for (UriPermission p : cr.getPersistedUriPermissions()) {
            if (!used.contains(p.getUri().toString())) {
                cr.releasePersistableUriPermission(p.getUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
        }
    }

    /** Abre o app como o ícone da tela inicial (volta para a tela já aberta, se houver). */
    private static PendingIntent open(Context c) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClass(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE);
    }

    /** Atualiza o widget e marca o alarme para o próximo aviso ou a próxima mudança do widget. */
    static void update(Context c) {
        long now = System.currentTimeMillis();
        long alarm = Long.MAX_VALUE;
        Task next = null; // a próxima tarefa pendente com hora marcada
        for (Task t : Task.all(c)) {
            if (t.done || t.when == 0) continue;
            if (t.when > now && (next == null || t.when < next.when)) next = t;
            if (t.alert >= 0 && !t.notified) alarm = Math.min(alarm, alertAt(t));
        }

        AppWidgetManager wm = AppWidgetManager.getInstance(c);
        ComponentName me = new ComponentName(c, Widget.class);
        if (wm.getAppWidgetIds(me).length > 0) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
            if (next == null) {
                v.setTextViewText(R.id.titulo, "Nenhuma tarefa agendada");
                v.setViewVisibility(R.id.timer, View.GONE);
                v.setViewVisibility(R.id.hora, View.GONE);
            } else {
                v.setTextViewText(R.id.titulo, next.text);
                // O cronômetro conta sozinho no launcher, sem acordar o app a cada segundo.
                v.setChronometer(R.id.timer, SystemClock.elapsedRealtime() + next.when - now, null, true);
                v.setChronometerCountDown(R.id.timer, true);
                v.setTextViewText(R.id.hora, Task.label(c, next.when, now));
                v.setViewVisibility(R.id.timer, View.VISIBLE);
                v.setViewVisibility(R.id.hora, View.VISIBLE);
                alarm = Math.min(alarm, next.when); // na hora, passa para a tarefa seguinte
                if (Task.day(next.when) != Task.day(now)) {
                    alarm = Math.min(alarm, Task.nextMidnight(now)); // à meia-noite, "amanhã" vira "hoje"
                }
            }
            v.setOnClickPendingIntent(android.R.id.background, open(c));
            wm.updateAppWidget(me, v);
        }

        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, new Intent(c, Widget.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (alarm == Long.MAX_VALUE) {
            am.cancel(pi);
        } else if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm, pi); // sem permissão: pode atrasar um pouco
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm, pi);
        }
    }
}
