// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dev.peanuts.app.PadFocus;
import dev.peanuts.app.PeanutBackgroundView;
import dev.peanuts.app.R;
import dev.peanuts.ui.Aceitos;
import dev.peanuts.ui.PUi;

/** Jogos de Switch aceitos: o nome e a versão de cada jogo que o Forja monta, com a busca pelo nome. Só diz a versão; nada aqui aponta para onde conseguir um jogo */
public final class JogosAceitos extends Activity {
    public static void abre(Context c, String busca) { c.startActivity(new Intent(c, JogosAceitos.class).putExtra("busca", busca)); }

    private List<Aceitos.Jogo> todos = Collections.emptyList();
    private final List<Object> linhas = new ArrayList<>();   // um jogo, ou o título de uma parte
    private EditText campo;
    private TextView conta, nada;
    private ListView lista;
    private final BaseAdapter adapta = new BaseAdapter() {
        @Override public int getCount() { return linhas.size(); }
        @Override public Object getItem(int i) { return linhas.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, ViewGroup pai) { return linha(linhas.get(i), v); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setDecorFitsSystemWindows(false);
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(PUi.col(this, R.color.pn_bg));
        f.addView(new PeanutBackgroundView(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        f.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        c.addView(PUi.header(this, PUi.back(this, v -> finish()), "Jogos de Switch aceitos", null, null));
        PUi.add(c, campo(b == null ? getIntent().getStringExtra("busca") : b.getString("busca")), 10);
        conta = PUi.small(this, "Lendo a lista…");
        PUi.add(c, conta, 10);
        nada = PUi.body(this, "");
        nada.setVisibility(View.GONE);
        PUi.add(c, nada, 12);
        lista = new ListView(this);
        lista.setDivider(null);
        lista.setClipToPadding(false);
        lista.setFastScrollEnabled(true);
        lista.setContentDescription("Jogos e versões");
        lista.setAdapter(adapta);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        p.topMargin = PUi.dp(this, 8);
        c.addView(lista, p);
        c.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets i = in.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
            int w = getResources().getDisplayMetrics().widthPixels, lado = Math.max(PUi.dp(this, 20), (w - i.left - i.right - PUi.dp(this, 900)) / 2);
            v.setPadding(lado + i.left, i.top + PUi.dp(this, 8), lado + i.right, i.bottom);
            return in;
        });
        setContentView(f);
        PadFocus.watch(getWindow());
        new Thread(() -> { List<Aceitos.Jogo> l = Aceitos.todos(getApplicationContext()); runOnUiThread(() -> { todos = l; mostra(); }); }, "aceitos").start();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("busca", campo.getText().toString()); }

    private View campo(String q) {
        LinearLayout l = PUi.row(this);
        l.setPadding(PUi.dp(this, 14), 0, PUi.dp(this, 4), 0);
        l.setBackground(PUi.round(PUi.col(this, R.color.pn_tint), PUi.dp(this, 999), 0, 0));
        ImageView lupa = new ImageView(this);
        lupa.setImageDrawable(PUi.icon(this, R.drawable.ic_search, R.color.pn_accent));
        lupa.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        l.addView(lupa, new LinearLayout.LayoutParams(PUi.dp(this, 22), PUi.dp(this, 22)));
        campo = new EditText(this);
        campo.setHint("Buscar pelo nome do jogo");
        campo.setText(q == null ? "" : q);
        campo.setSingleLine(true);
        campo.setBackground(null);
        campo.setTextSize(16);
        campo.setTextColor(PUi.col(this, R.color.pn_text));
        campo.setHintTextColor(PUi.col(this, R.color.pn_text_2));
        campo.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        campo.setPadding(PUi.dp(this, 10), 0, PUi.dp(this, 6), 0);
        l.addView(campo, new LinearLayout.LayoutParams(0, PUi.dp(this, 48), 1));
        TextView x = PUi.text(this, "Limpar", 14, R.color.pn_accent, 700);
        x.setPadding(PUi.dp(this, 12), PUi.dp(this, 12), PUi.dp(this, 12), PUi.dp(this, 12));
        x.setBackground(PUi.ripple(this, PUi.round(PUi.col(this, R.color.pn_tint), PUi.dp(this, 999), 0, 0)));
        x.setFocusable(true);
        x.setOnClickListener(v -> campo.setText(""));
        x.setVisibility(campo.length() == 0 ? View.INVISIBLE : View.VISIBLE);
        l.addView(x, PUi.wrap());
        campo.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { x.setVisibility(s.length() == 0 ? View.INVISIBLE : View.VISIBLE); mostra(); }
        });
        campo.setOnEditorActionListener((v, id, e) -> {
            InputMethodManager m = getSystemService(InputMethodManager.class);
            if (m != null) m.hideSoftInputFromWindow(campo.getWindowToken(), 0);
            campo.clearFocus();
            return true;
        });
        return l;
    }

    private void mostra() {
        if (todos.isEmpty()) return;
        String q = campo.getText().toString().trim();
        List<List<Aceitos.Jogo>> r = Aceitos.busca(todos, q);
        int n = r.get(0).size();
        linhas.clear();
        linhas.addAll(r.get(0));
        if (!r.get(1).isEmpty()) { linhas.add("Parecidos"); linhas.addAll(r.get(1)); }
        conta.setText(n == 0 ? "" : (n == 1 ? "1 jogo" : n + " jogos") + ". O arquivo do seu jogo precisa estar numa das versões embaixo do nome dele.");
        conta.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        nada.setText("Nenhum jogo combina com “" + q + "”. Tente só uma parte do nome.");
        nada.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
        adapta.notifyDataSetChanged();
        lista.setSelection(0);
    }

    private View linha(Object o, View velha) {
        LinearLayout l = velha instanceof LinearLayout ? (LinearLayout) velha : null;
        if (l == null) {
            l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL);
            l.setPadding(PUi.dp(this, 6), PUi.dp(this, 10), PUi.dp(this, 24), PUi.dp(this, 10));
            l.addView(PUi.text(this, "", 16, R.color.pn_text, 700));
            TextView v = PUi.text(this, "", 14, R.color.pn_accent, 600);
            v.setPadding(0, PUi.dp(this, 2), 0, 0);
            l.addView(v);
        }
        TextView a = (TextView) l.getChildAt(0), b = (TextView) l.getChildAt(1);
        boolean j = o instanceof Aceitos.Jogo;
        a.setText(j ? ((Aceitos.Jogo) o).nome : (String) o);
        a.setTextColor(PUi.col(this, j ? R.color.pn_text : R.color.pn_text_2));
        b.setVisibility(j ? View.VISIBLE : View.GONE);
        if (j) b.setText(((Aceitos.Jogo) o).versoes + (app.forja.core.OutraVersao.emTeste(((Aceitos.Jogo) o).id) ? ". Outra versão: em teste, na página do jogo" : ""));
        return l;
    }
}
