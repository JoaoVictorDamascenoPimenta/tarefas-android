package app.tarefas;

import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Lista de tarefas numa única Activity, só com o que já vem no Android:
 * sem AndroidX, sem Kotlin, sem layouts em XML.
 *
 * Cada tarefa é uma String: '0' (pendente) ou '1' (concluída) + o texto.
 * A lista inteira fica salva numa SharedPreference, uma tarefa por linha.
 */
public class Main extends Activity implements AdapterView.OnItemClickListener,
        AdapterView.OnItemLongClickListener, TextView.OnEditorActionListener,
        View.OnClickListener, DialogInterface.OnClickListener {

    private final ArrayList<String> items = new ArrayList<>();
    private SharedPreferences prefs;
    private ListView list;
    private EditText input;
    private EditText editField; // campo do diálogo de edição
    private int editing = -1;   // posição da tarefa sendo editada

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View view, ViewGroup parent) {
            CheckBox row = (CheckBox) view; // reaproveita a linha que saiu da tela
            if (row == null) {
                row = new CheckBox(Main.this);
                row.setClickable(false); // quem trata o toque é a ListView
                row.setFocusable(false);
                row.setTextSize(18);
                row.setMinHeight(dp(56));
                row.setPadding(dp(16), dp(12), dp(16), dp(12));
            }
            String item = items.get(i);
            String text = item.substring(1);
            boolean done = item.charAt(0) == '1';
            boolean sameItem = text.contentEquals(row.getText());
            row.setText(text);
            row.setChecked(done);
            if (!sameItem) row.jumpDrawablesToCurrentState(); // só anima ao marcar/desmarcar
            int flags = row.getPaintFlags();
            row.setPaintFlags(done ? flags | Paint.STRIKE_THRU_TEXT_FLAG
                                   : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
            row.setAlpha(done ? 0.5f : 1f);
            return row;
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("tarefas", MODE_PRIVATE);
        for (String line : prefs.getString("lista", "").split("\n")) {
            // Só aceita "0texto" ou "1texto"; qualquer outra coisa é descartada.
            if (line.length() > 1 && (line.charAt(0) == '0' || line.charAt(0) == '1')) items.add(line);
        }

        list = new ListView(this);
        list.setId(1);
        list.setAdapter(adapter);
        list.setOnItemClickListener(this);
        list.setOnItemLongClickListener(this);
        list.setPadding(dp(8), dp(4), dp(8), dp(4));
        list.setClipToPadding(false);

        TextView empty = new TextView(this);
        empty.setText("Nenhuma tarefa\n\nToque numa tarefa para concluí-la.\n"
                + "Toque e segure para editar ou excluir.");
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
        refresh();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "Limpar concluídas");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() != 1) return super.onOptionsItemSelected(item);
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).charAt(0) == '1') items.remove(i);
        }
        save();
        return true;
    }

    /** Botão "+". */
    @Override
    public void onClick(View v) {
        add();
    }

    /** Tecla "Concluído"/Enter do teclado: adiciona e deixa o teclado aberto para a próxima. */
    @Override
    public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
        if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) add();
        return true;
    }

    /** Toque: marca/desmarca a tarefa. */
    @Override
    public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
        String item = items.get(pos);
        items.set(pos, (item.charAt(0) == '1' ? "0" : "1") + item.substring(1));
        save();
    }

    /** Toque longo: diálogo para editar ou excluir. */
    @Override
    public boolean onItemLongClick(AdapterView<?> parent, View view, int pos, long id) {
        editing = pos;
        editField = new EditText(this);
        editField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editField.setText(items.get(pos).substring(1));
        editField.setSelection(editField.length());
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(editField);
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
        if (editing < 0 || editing >= items.size()) return;
        if (which == DialogInterface.BUTTON_NEUTRAL) {
            items.remove(editing);
        } else {
            String text = clean(editField.getText());
            if (text.isEmpty()) return; // texto apagado: mantém o anterior
            items.set(editing, items.get(editing).charAt(0) + text);
        }
        editing = -1;
        save();
    }

    private void add() {
        String text = clean(input.getText());
        if (text.isEmpty()) return;
        items.add("0" + text);
        input.setText("");
        save();
        list.setSelection(items.size() - 1);
    }

    /** Grava em segundo plano (apply) e atualiza a tela. */
    private void save() {
        // Sem '\n' no final: se o valor terminar em quebra de linha, o gravador de XML das
        // SharedPreferences acrescenta espaços de indentação, que voltariam como uma linha a mais.
        prefs.edit().putString("lista", String.join("\n", items)).apply();
        refresh();
    }

    private void refresh() {
        int pending = 0;
        for (String item : items) if (item.charAt(0) == '0') pending++;
        ActionBar bar = getActionBar();
        if (bar != null) {
            bar.setSubtitle(pending == 0 ? null : pending == 1 ? "1 pendente" : pending + " pendentes");
        }
        adapter.notifyDataSetChanged();
    }

    /** Uma tarefa ocupa uma linha só, então quebras de linha (de texto colado) viram espaço. */
    private static String clean(CharSequence s) {
        return s.toString().replace('\n', ' ').replace('\r', ' ').trim();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
