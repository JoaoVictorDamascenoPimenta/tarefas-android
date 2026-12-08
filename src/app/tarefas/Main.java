package app.tarefas;

import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.NotificationManager;
import android.app.TimePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.ArrayList;
import java.util.Calendar;

/**
 * Lista de tarefas numa única Activity, só com o que já vem no Android:
 * sem AndroidX, sem Kotlin, sem layouts em XML.
 *
 * As tarefas e a gravação ficam em Task; avisos, alarme e widget, em Widget.
 */
public class Main extends Activity implements AdapterView.OnItemClickListener,
        AdapterView.OnItemLongClickListener, TextView.OnEditorActionListener,
        View.OnClickListener, DialogInterface.OnClickListener,
        DatePickerDialog.OnDateSetListener, TimePickerDialog.OnTimeSetListener, Runnable {

    /** Opções de aviso, em minutos antes da hora marcada (-1 = sem aviso). */
    private static final int[] ALERTS = {-1, 0, 5, 10, 15, 30, 60, 1440};
    private static final String[] ALERT_NAMES = {"Sem aviso", "Avisar na hora",
            "Avisar 5 min antes", "Avisar 10 min antes", "Avisar 15 min antes",
            "Avisar 30 min antes", "Avisar 1 hora antes", "Avisar 1 dia antes"};
    private static final int DEFAULT_ALERT = 4; // 15 min antes
    private static final int LATE = 0xFFE53935; // vermelho das tarefas atrasadas

    private ArrayList<Task> items;
    private ListView list;
    private EditText input;
    private ColorStateList infoColor; // cor normal da linha da hora
    private boolean resumed;
    private int seen; // Task.version quando a tela foi desenhada

    // Diálogo de edição
    private Task editing;
    private long editWhen; // data e hora escolhidas no diálogo (0 = sem data)
    private String editSound, editSoundName; // som escolhido no diálogo (null = padrão)
    private EditText editField;
    private Button whenButton, clearButton, soundButton, soundClear;
    private View soundRow;
    private Spinner alertSpinner;
    private final Calendar pick = Calendar.getInstance();

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return items.get(i).id; }

        @Override
        public View getView(int i, View row, ViewGroup parent) {
            if (row == null) row = newRow(); // senão reaproveita a linha que saiu da tela
            Task t = items.get(i);
            CheckBox box = (CheckBox) ((ViewGroup) row).getChildAt(0);
            TextView title = line(row, 0);
            boolean sameTask = row.getTag() == t;
            row.setTag(t);
            box.setChecked(t.done);
            if (!sameTask) box.jumpDrawablesToCurrentState(); // só anima ao marcar/desmarcar
            title.setText(t.text);
            int flags = title.getPaintFlags();
            title.setPaintFlags(t.done ? flags | Paint.STRIKE_THRU_TEXT_FLAG
                                       : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
            row.setAlpha(t.done ? 0.5f : 1f);
            showTime(row, System.currentTimeMillis());
            return row;
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        items = Task.all(this);
        Widget.channel(this); // já cria o canal "Lembretes" (o som dele se escolhe nas configurações)

        list = new ListView(this);
        list.setId(1);
        list.setAdapter(adapter);
        list.setOnItemClickListener(this);
        list.setOnItemLongClickListener(this);
        list.setPadding(0, dp(4), 0, dp(4));
        list.setClipToPadding(false);

        TextView empty = new TextView(this);
        empty.setText("Nenhuma tarefa\n\nToque numa tarefa para concluí-la.\n"
                + "Toque e segure para editar, agendar ou excluir.");
        empty.setGravity(Gravity.CENTER);
        empty.setAlpha(0.6f);
        empty.setPadding(dp(32), 0, dp(32), 0);
        list.setEmptyView(empty);

        FrameLayout content = new FrameLayout(this);
        content.addView(list);
        content.addView(empty);

        input = new EditText(this);
        input.setId(2);
        input.setHint("Nova tarefa");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setOnEditorActionListener(this);

        Button add = new Button(this, null, android.R.attr.borderlessButtonStyle);
        add.setText("+");
        add.setTextSize(28);
        add.setContentDescription("Adicionar");
        add.setOnClickListener(this);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), 0, dp(4), dp(4));
        bar.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        bar.addView(add, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(bar);
        setContentView(root);
        Widget.update(this); // refaz o alarme (o Android o apaga se o app for forçado a parar)
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        refresh(); // algo pode ter mudado com a tela fechada (ex.: "Concluir" no aviso)
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        list.removeCallbacks(this);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "Limpar concluídas");
        if (AppWidgetManager.getInstance(this).isRequestPinAppWidgetSupported()) {
            menu.add(0, 2, 0, "Adicionar widget à tela inicial");
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == 1) {
            for (int i = items.size() - 1; i >= 0; i--) {
                if (items.get(i).done) items.remove(i);
            }
            save();
        } else if (item.getItemId() == 2) {
            // O launcher mostra o widget e pergunta se pode pôr na tela inicial.
            AppWidgetManager.getInstance(this)
                    .requestPinAppWidget(new ComponentName(this, Widget.class), null, null);
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    /** Botões "+", da data e hora, do som, e os "✕" (tirar a data, voltar ao som padrão). */
    @Override
    public void onClick(View v) {
        if (v == whenButton) {
            Calendar c = Calendar.getInstance();
            if (editWhen != 0) c.setTimeInMillis(editWhen);
            DatePickerDialog d = new DatePickerDialog(this, this, c.get(Calendar.YEAR),
                    c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            d.getDatePicker().setMinDate(System.currentTimeMillis() - 1000); // de hoje em diante
            d.show();
        } else if (v == clearButton) {
            editWhen = 0;
            showWhen();
        } else if (v == soundButton) {
            // Seletor de arquivos do Android, só com áudios.
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 1);
        } else if (v == soundClear) {
            editSound = null;
            showWhen();
        } else {
            add();
        }
    }

    /** Arquivo de áudio escolhido para o aviso. */
    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null || soundButton == null) return;
        Uri uri = data.getData();
        try {
            // Guarda a permissão de ler o arquivo, para o aviso tocá-lo mesmo depois de reiniciar.
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException e) {
            // sem permissão guardada: toca até o celular reiniciar, depois volta ao som padrão
        }
        editSound = uri.toString();
        editSoundName = uri.getLastPathSegment();
        try (Cursor c = getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) editSoundName = c.getString(0);
        } catch (RuntimeException e) {
            // fica com o fim do endereço como nome
        }
        showWhen();
    }

    /** Dia escolhido no calendário: agora, a hora. */
    @Override
    public void onDateSet(DatePicker view, int year, int month, int day) {
        pick.set(year, month, day);
        Calendar c = Calendar.getInstance();
        if (editWhen != 0) {
            c.setTimeInMillis(editWhen);
        } else {
            c.add(Calendar.HOUR_OF_DAY, 1); // sugere a próxima hora cheia
            c.set(Calendar.MINUTE, 0);
        }
        new TimePickerDialog(this, this, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE),
                DateFormat.is24HourFormat(this)).show();
    }

    @Override
    public void onTimeSet(TimePicker view, int hour, int minute) {
        pick.set(Calendar.HOUR_OF_DAY, hour);
        pick.set(Calendar.MINUTE, minute);
        pick.set(Calendar.SECOND, 0);
        pick.set(Calendar.MILLISECOND, 0);
        long when = pick.getTimeInMillis();
        if (editWhen == 0) {
            // Primeira vez: avisa 15 min antes; se já faltar menos que isso, avisa na hora.
            boolean soon = when - ALERTS[DEFAULT_ALERT] * 60000L <= System.currentTimeMillis();
            alertSpinner.setSelection(soon ? 1 : DEFAULT_ALERT);
        }
        editWhen = when;
        showWhen();
    }

    /** Tecla "Concluído"/Enter do teclado: adiciona e deixa o teclado aberto para a próxima. */
    @Override
    public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
        if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) add();
        return true;
    }

    /** Toque: marca/desmarca a tarefa. */
    @Override
    public void onItemClick(AdapterView<?> parent, View row, int pos, long id) {
        Task t = (Task) row.getTag(); // a tarefa que está desenhada na linha
        t.done = !t.done;
        if (t.done) cancelAlert(t);
        save();
    }

    /** Toque longo: diálogo para editar, agendar (data, hora e aviso) ou excluir. */
    @Override
    public boolean onItemLongClick(AdapterView<?> parent, View row, int pos, long id) {
        editing = (Task) row.getTag();
        editWhen = editing.when;

        editField = new EditText(this);
        editField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editField.setText(editing.text);
        editField.setSelection(editField.length());

        whenButton = new Button(this, null, android.R.attr.borderlessButtonStyle);
        whenButton.setAllCaps(false);
        whenButton.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        whenButton.setOnClickListener(this);
        clearButton = new Button(this, null, android.R.attr.borderlessButtonStyle);
        clearButton.setText("✕");
        clearButton.setContentDescription("Tirar a data");
        clearButton.setOnClickListener(this);
        LinearLayout whenRow = new LinearLayout(this);
        whenRow.setGravity(Gravity.CENTER_VERTICAL);
        whenRow.addView(whenButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        whenRow.addView(clearButton, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        ArrayAdapter<String> names = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, ALERT_NAMES);
        names.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        alertSpinner = new Spinner(this);
        alertSpinner.setAdapter(names);
        for (int i = 0; i < ALERTS.length; i++) if (ALERTS[i] == editing.alert) alertSpinner.setSelection(i);

        editSound = editing.sound;
        editSoundName = editing.soundName;
        soundButton = new Button(this, null, android.R.attr.borderlessButtonStyle);
        soundButton.setAllCaps(false);
        soundButton.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        soundButton.setSingleLine();
        soundButton.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        soundButton.setOnClickListener(this);
        soundClear = new Button(this, null, android.R.attr.borderlessButtonStyle);
        soundClear.setText("✕");
        soundClear.setContentDescription("Voltar ao som padrão");
        soundClear.setOnClickListener(this);
        LinearLayout soundLine = new LinearLayout(this);
        soundLine.setGravity(Gravity.CENTER_VERTICAL);
        soundLine.addView(soundButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        soundLine.addView(soundClear, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        soundRow = soundLine;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(editField);
        box.addView(whenRow);
        box.addView(alertSpinner);
        box.addView(soundRow);
        showWhen();

        new AlertDialog.Builder(this)
                .setTitle("Editar tarefa")
                .setView(box)
                .setPositiveButton("Salvar", this)
                .setNeutralButton("Excluir", this)
                .setNegativeButton("Cancelar", null)
                .show();
        return true;
    }

    /** Botões "Salvar" e "Excluir" do diálogo. */
    @Override
    public void onClick(DialogInterface dialog, int which) {
        Task t = editing;
        if (which == DialogInterface.BUTTON_NEUTRAL) {
            items.remove(t);
            cancelAlert(t);
        } else {
            String text = clean(editField.getText());
            if (!text.isEmpty()) t.text = text; // texto apagado: mantém o anterior
            int alert = editWhen == 0 ? -1 : ALERTS[alertSpinner.getSelectedItemPosition()];
            if (editWhen != t.when || alert != t.alert) {
                t.when = editWhen;
                t.alert = alert;
                t.notified = editWhen <= System.currentTimeMillis(); // hora que já passou: sem aviso
                cancelAlert(t);
            }
            t.sound = editWhen == 0 ? null : editSound; // sem data, sem aviso: o som não serve
            t.soundName = t.sound == null ? null : editSoundName;
        }
        save();
    }

    /** No diálogo: a data e hora escolhidas (ou o convite para escolher) e, com data, o aviso e o som. */
    private void showWhen() {
        boolean set = editWhen != 0;
        whenButton.setText(set ? "📅  " + Task.label(this, editWhen, System.currentTimeMillis())
                               : "📅  Definir data e hora");
        clearButton.setVisibility(set ? View.VISIBLE : View.GONE);
        alertSpinner.setVisibility(set ? View.VISIBLE : View.GONE);
        soundRow.setVisibility(set ? View.VISIBLE : View.GONE);
        soundButton.setText(editSound == null ? "🎵  Som do aviso: padrão" : "🎵  " + editSoundName);
        soundClear.setVisibility(editSound == null ? View.GONE : View.VISIBLE);
    }

    private void add() {
        String text = clean(input.getText());
        if (text.isEmpty()) return;
        Task t = new Task();
        t.id = Task.nextId(this);
        t.text = text;
        items.add(t);
        input.setText("");
        save();
        list.setSelection(items.size() - 1); // sem data, fica no fim da lista
    }

    /** Linha da lista: caixa de marcar e o texto, com a hora marcada embaixo. */
    private View newRow() {
        CheckBox box = new CheckBox(this);
        box.setClickable(false); // quem trata o toque é a ListView
        box.setFocusable(false);

        TextView title = new TextView(this);
        title.setTextAppearance(android.R.style.TextAppearance_DeviceDefault);
        title.setTextSize(18);
        TextView info = new TextView(this);
        info.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Small);
        info.setFontFeatureSettings("tnum"); // algarismos da mesma largura: o contador não balança
        if (infoColor == null) infoColor = info.getTextColors();

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(dp(8), 0, 0, 0);
        text.addView(title);
        text.addView(info);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(12), dp(8), dp(16), dp(8));
        row.addView(box);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    /** Texto da linha: 0 = a tarefa, 1 = a hora marcada. */
    private static TextView line(View row, int i) {
        return (TextView) ((ViewGroup) ((ViewGroup) row).getChildAt(1)).getChildAt(i);
    }

    /** Linha da hora: quanto falta (ou quanto passou) e a data e hora marcadas. */
    private void showTime(View row, long now) {
        Task t = (Task) row.getTag();
        TextView info = line(row, 1);
        info.setVisibility(t.when == 0 ? View.GONE : View.VISIBLE);
        if (t.when == 0) return;
        String when = Task.label(this, t.when, now);
        long left = t.when - now;
        boolean late = !t.done && left <= 0;
        if (t.done) {
            info.setText(when);
        } else if (late) {
            info.setText("Atrasada " + Task.duration(-left) + "  ·  " + when);
        } else {
            // + 999: arredonda para cima, como um cronômetro regressivo (mostra 00:01 no último segundo)
            info.setText("⏱ " + Task.duration(left + 999) + "  ·  " + when + (t.alert >= 0 ? "  🔔" : ""));
        }
        if (late) info.setTextColor(LATE);
        else info.setTextColor(infoColor);
    }

    /** Uma vez por segundo, com a tela aberta: atualiza os contadores das linhas visíveis. */
    @Override
    public void run() {
        if (seen != Task.version) { // mudou fora da tela (ex.: "Concluir" no aviso)
            refresh();
            return;
        }
        long now = System.currentTimeMillis();
        for (int i = list.getChildCount() - 1; i >= 0; i--) showTime(list.getChildAt(i), now);
        list.postDelayed(this, 1000 - now % 1000); // na virada do próximo segundo
    }

    /** Grava (o que também atualiza o widget e o alarme) e redesenha a tela. */
    private void save() {
        Task.save(this);
        Widget.cleanSounds(this);
        refresh();
    }

    /** Redesenha a lista e o subtítulo; liga o contador se alguma pendente tiver hora marcada. */
    private void refresh() {
        seen = Task.version;
        int pending = 0;
        boolean timed = false;
        for (Task t : items) {
            if (t.done) continue;
            pending++;
            if (t.when != 0) timed = true;
        }
        ActionBar bar = getActionBar();
        if (bar != null) {
            bar.setSubtitle(pending == 0 ? null : pending == 1 ? "1 pendente" : pending + " pendentes");
        }
        adapter.notifyDataSetChanged();
        list.removeCallbacks(this);
        if (resumed && timed) list.postDelayed(this, 1000 - System.currentTimeMillis() % 1000);
    }

    /** Tira o aviso da tarefa da barra de notificações, se estiver lá. */
    private void cancelAlert(Task t) {
        getSystemService(NotificationManager.class).cancel(t.id);
    }

    /** Uma tarefa ocupa uma linha só, então quebras de linha (de texto colado) viram espaço. */
    private static String clean(CharSequence s) {
        return s.toString().replace('\n', ' ').replace('\r', ' ').trim();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
