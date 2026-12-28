package dev.peanuts.amiibo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.net.Uri;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import dev.peanuts.app.R;
import dev.peanuts.ui.Feel;
import dev.peanuts.ui.Icons;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/**
 * The game page's amiibo area (dev.peanuts.ui.GamePage, GameAreas.AMIIBO): the game's amiibo switch first (AmiiboSwitch: amiibo is on only where the
 * player turns it on), then the player's own amiibo that fit the game, then every amiibo that fits it (AmiiboAPI's table), as square cards with their
 * names; a search over all of them; Import of .bin files, folders and ZIP packs. An amiibo opens its own page in the area: its picture, name, series and
 * type, what it does in this game, the game's data on it with Reset game data, and the other games that use it. Pictures load as the area opens
 * (AmiiboPictures), once the player has turned them on (Settings › Users › amiibo pictures, off by default); Peanuts' own card stands in until then, offline
 * and for one that is not there. B goes from an amiibo's page back to the pictures (GamePage.onBack asks {@link #back}).
 */
public final class AmiiboPage {
    private AmiiboPage() {}

    public static final int REQ_FILES = 94, REQ_FOLDER = 95;   // free in MainActivity.onActivityResult (test_request_codes)
    private static LinearLayout body;
    private static Activity owner;
    private static String titleId, game, query = "", detail;
    private static boolean wide, waiting;

    /** The tile's line: "2 of yours fit, 35 in all"; "Off for this game" while amiibo is off for it */
    public static CharSequence tileLine(Context c, String titleId) {
        if (!AmiiboSwitch.on(c, titleId)) return "Desligado neste jogo";
        AmiiboDb db = AmiiboStand.db(c);
        List<AmiiboDb.Amiibo> fit = db.fitting(titleId);
        int mine = AmiiboStore.forGame(AmiiboStore.list(c.getFilesDir()), titleId, ids(fit)).size();
        if (fit.isEmpty()) return mine > 0 ? count(mine, "dos seus", "dos seus") : "Importar os seus amiibo";
        return (mine > 0 ? mine + " dos seus servem, " : "") + fit.size() + " no total";
    }

    /** The area into its body; wide: the Thor's or a tablet's page (six pictures a row), else three */
    public static void area(Activity a, LinearLayout into, String titleId, String game, boolean wide) {
        if (!titleId.equals(AmiiboPage.titleId)) { query = ""; detail = null; }
        owner = a; body = into; AmiiboPage.titleId = titleId; AmiiboPage.game = game; AmiiboPage.wide = wide;
        build();
    }

    /** GamePage.onBack: from an amiibo's page, or a search, back to the pictures; true when it went back */
    public static boolean back() {
        if (body == null || !body.isAttachedToWindow()) return false;
        if (detail != null) { detail = null; build(); return true; }
        if (!query.isEmpty()) { query = ""; build(); return true; }
        return false;
    }

    /** The area is left (another area, the tiles) */
    public static void leave() { detail = null; query = ""; body = null; owner = null; }   // owner too: the page's Activity is not kept after it

    private static void build() {
        Activity a = owner;
        if (a == null || body == null) return;
        body.removeAllViews();
        if (detail != null) { detailPage(a, detail); return; }
        AmiiboDb db = AmiiboStand.db(a);
        List<AmiiboDb.Amiibo> fit = db.fitting(titleId);
        Set<String> fitIds = ids(fit);
        List<AmiiboStore.Own> all = AmiiboStore.list(a.getFilesDir()), mine = AmiiboStore.forGame(all, titleId, fitIds);

        // Search and Import, at the right of the area's first line
        LinearLayout top = PUi.row(a);
        EditText search = searchField(a);
        top.addView(search, PUi.weight());
        View imp = PUi.button(a, "Importar", PUi.Kind.PRIMARY, Feel.button(v -> importSheet(a)));
        LinearLayout.LayoutParams lp = PUi.wrap();
        lp.setMarginStart(PUi.dp(a, 10));
        top.addView(imp, lp);
        PUi.add(body, top, 2);

        if (!query.isEmpty()) { results(a, db, all); return; }
        PUi.add(body, switchRow(a), 14);
        PUi.add(body, PUi.section(a, "Os seus"), 18);
        if (mine.isEmpty()) {
            TextView none = PUi.add(body, PUi.small(a, all.isEmpty() ? "Você ainda não tem nenhum. Importe arquivos .bin, uma pasta ou um ZIP dos seus próprios amiibo, ou escolha um no jogo."
                    : "Nenhum dos seus serve neste jogo ainda."), 8);
            none.setPadding(PUi.dp(a, 4), 0, PUi.dp(a, 4), 0);
        } else {
            List<Item> items = new ArrayList<>();
            for (AmiiboStore.Own o : mine) items.add(new Item(db.get(o.id), o));
            grid(a, body, items);
            int other = all.size() - mine.size();
            if (other > 0) PUi.add(body, PUi.small(a, other == 1 ? "Mais 1 dos seus não serve neste jogo." : other + " dos seus não servem neste jogo."), 8)
                    .setPadding(PUi.dp(a, 4), 0, PUi.dp(a, 4), 0);
        }
        Set<String> own = new HashSet<>();
        for (AmiiboStore.Own o : mine) own.add(o.id);
        List<Item> rest = new ArrayList<>();
        for (AmiiboDb.Amiibo x : fit) if (!own.contains(x.id)) rest.add(new Item(x, null));
        if (!rest.isEmpty()) {
            PUi.add(body, PUi.section(a, "Servem em " + game), 22);
            grid(a, body, rest);
        } else if (fit.isEmpty()) {
            PUi.add(body, PUi.small(a, "A AmiiboAPI não lista nenhum amiibo para este jogo. Ele procurou um, então qualquer um dos seus pode ser colocado."), 14)
                    .setPadding(PUi.dp(a, 4), 0, PUi.dp(a, 4), 0);
        }
        PUi.add(body, PUi.small(a, (AmiiboSwitch.picturesOn(a) ? "Fotos e nomes vêm da AmiiboAPI."
                : "Os nomes vêm da lista da AmiiboAPI no app. As fotos aparecem depois de ligar em Ajustes › Usuários › Fotos dos amiibo.")
                + " Cada jogo guarda os próprios dados num amiibo; nada é gravado numa figura."), 18)
                .setPadding(PUi.dp(a, 4), 0, PUi.dp(a, 4), 0);
    }

    /** The game's amiibo switch (the same as the one in its Game options): placing needs it on, from the game's next start */
    private static View switchRow(Activity a) {
        boolean on = AmiiboSwitch.on(a, titleId);
        LinearLayout card = PUi.listCard(a);
        PUi.Setting row = new PUi.Setting(a, "", "amiibo em " + game, null)
                .value(on ? AmiiboSwitch.ON + "." : "Desligado: " + game + " não acha nenhum amiibo. Ligue para colocar os seus, a partir da próxima abertura.")
                .toggle(a, on, (b, now) -> { Feel.toggled(b, now); AmiiboSwitch.game(a, titleId, now); b.post(AmiiboPage::build); });
        row.view.setOnClickListener(v -> row.toggle.toggle());
        Icons.tile((TextView) row.view.getChildAt(0), "amiibo");   // the stand, as the tile and the Game options row show it
        card.addView(row.view);
        return card;
    }

    private static void results(Activity a, AmiiboDb db, List<AmiiboStore.Own> all) {
        String q = query.toLowerCase(Locale.ROOT);
        List<Item> items = new ArrayList<>();
        for (AmiiboStore.Own o : all) { AmiiboDb.Amiibo x = db.get(o.id); if (matches(db, x, q)) items.add(new Item(x, o)); }
        for (AmiiboDb.Amiibo x : db.all()) if (matches(db, x, q)) items.add(new Item(x, null));
        PUi.add(body, PUi.section(a, items.isEmpty() ? "Nenhum amiibo encontrado" : items.size() == 1 ? "1 amiibo" : items.size() + " amiibo"), 18);
        grid(a, body, items.subList(0, Math.min(items.size(), 120)));
    }

    static boolean matches(AmiiboDb db, AmiiboDb.Amiibo x, String q) {
        if (x.title().toLowerCase(Locale.ROOT).contains(q)) return true;
        String s = db.series(x), g = db.gameSeries(x);
        return s != null && s.toLowerCase(Locale.ROOT).contains(q) || g != null && g.toLowerCase(Locale.ROOT).contains(q);
    }

    private static EditText searchField(Activity a) {
        EditText e = new EditText(a);
        e.setSingleLine(true);
        e.setHint("Buscar em todos os amiibo");
        e.setText(query);
        e.setTextSize(15);
        e.setTextColor(PUi.col(a, R.color.pn_text));
        e.setHintTextColor(PUi.col(a, R.color.pn_text_2));
        e.setBackground(PUi.round(PUi.col(a, R.color.pn_card), PUi.dp(a, 14), PUi.col(a, R.color.pn_card_stroke), PUi.dp(a, 1)));
        e.setPadding(PUi.dp(a, 14), PUi.dp(a, 10), PUi.dp(a, 14), PUi.dp(a, 10));
        android.graphics.drawable.Drawable mag = Icons.get(a, "search", Icons.Ink.QUIET);
        if (mag != null) { mag.setBounds(0, 0, PUi.dp(a, 20), PUi.dp(a, 20)); e.setCompoundDrawablesRelative(mag, null, null, null); e.setCompoundDrawablePadding(PUi.dp(a, 10)); }
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s.toString().trim();
                if (q.equals(query)) return;
                boolean was = query.isEmpty();
                query = q;
                if (was != q.isEmpty() || !q.isEmpty()) { int at = e.getSelectionEnd(); build(); refocus(at); }
            }
        });
        return e;
    }

    private static void refocus(int at) {
        if (body == null || body.getChildCount() == 0 || !(body.getChildAt(0) instanceof LinearLayout)) return;
        View f = ((LinearLayout) body.getChildAt(0)).getChildAt(0);
        if (f instanceof EditText) { f.requestFocus(); ((EditText) f).setSelection(Math.min(at, ((EditText) f).length())); }
    }

    // ---- the pictures ----

    static final class Item {
        final AmiiboDb.Amiibo a; final AmiiboStore.Own own;
        Item(AmiiboDb.Amiibo a, AmiiboStore.Own own) { this.a = a; this.own = own; }
    }

    private static void grid(Activity a, LinearLayout into, List<Item> items) {
        int cols = wide ? 6 : 3;
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % cols == 0) { row = PUi.row(a); row.setGravity(Gravity.TOP); PUi.add(into, row, i == 0 ? 8 : 10); }
            Item it = items.get(i);
            View cell = cell(a, it.a, it.own == null ? null : it.own.key, () -> { detail = it.own != null ? "own:" + it.own.key : "id:" + it.a.id; build(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i % cols != 0) lp.setMarginStart(PUi.dp(a, 10));
            row.addView(cell, lp);
        }
        if (row != null) for (int k = items.size() % cols; k != 0 && k < cols; k++) {   // the last row's empty places keep the pictures' size
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1);
            lp.setMarginStart(PUi.dp(a, 10));
            row.addView(new View(a), lp);
        }
    }

    /** One amiibo: its picture on a square card (focusable), its name under it */
    static View cell(Activity a, AmiiboDb.Amiibo x, String key, Runnable open) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        Square card = new Square(a);
        card.setBackground(PUi.round(PUi.col(a, R.color.pn_card), PUi.dp(a, 18), PUi.col(a, R.color.pn_card_stroke), PUi.dp(a, 1)));
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription(x.title() + (key != null ? ", seu" : ""));
        card.setOnClickListener(Feel.row(v -> open.run()));
        picture(a, card, x.id, PUi.dp(a, 150));
        col.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView name = PUi.text(a, x.title(), 13, R.color.pn_text_2, 500);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        PUi.add(col, name, 6);
        return col;
    }

    /** The picture of an amiibo into a card: Peanuts' own card (the stand icon) at once, the picture when it has come (none while the pictures are off) */
    static void picture(Context c, FrameLayout card, String id, int px) {
        ImageView img = new ImageView(c);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = PUi.dp(c, 10);
        img.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.Drawable stand = Icons.get(c, "amiibo", Icons.Ink.QUIET);
        if (stand != null) img.setImageDrawable(new android.graphics.drawable.InsetDrawable(stand, PUi.dp(c, 18)));
        img.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        img.setTag(id);
        AmiiboPictures.load(c, id, px, b -> { if (b != null && id.equals(img.getTag())) { img.setImageBitmap(b); img.setAlpha(0f); img.animate().alpha(1f).setDuration(160).start(); } });
    }

    /** A view as tall as it is wide */
    static final class Square extends FrameLayout {
        Square(Context c) {
            super(c);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), PUi.dp(v.getContext(), 18)); }
            });
            setClipToOutline(true);
        }
        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w), MeasureSpec.EXACTLY)); }
    }

    // ---- an amiibo's page ----

    private static void detailPage(Activity a, String which) {
        AmiiboDb db = AmiiboStand.db(a);
        AmiiboStore.Own own = which.startsWith("own:") ? AmiiboStore.find(a.getFilesDir(), which.substring(4)) : null;
        String id = own != null ? own.id : which.substring(3);
        if (own == null && which.startsWith("own:")) { detail = null; build(); return; }   // removed meanwhile
        AmiiboDb.Amiibo x = db.get(id);
        LinearLayout top = PUi.row(a);
        top.setGravity(Gravity.TOP);
        Square pic = new Square(a);
        pic.setBackground(PUi.round(PUi.col(a, R.color.pn_card), PUi.dp(a, 22), PUi.col(a, R.color.pn_card_stroke), PUi.dp(a, 1)));
        picture(a, pic, id, PUi.dp(a, 320));
        top.addView(pic, new LinearLayout.LayoutParams(PUi.dp(a, wide ? 180 : 130), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout info = new LinearLayout(a);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = PUi.weight();
        ilp.setMarginStart(PUi.dp(a, 18));
        top.addView(info, ilp);
        TextView name = PUi.text(a, x.title(), 22, R.color.pn_text, 800);
        name.setAccessibilityHeading(true);
        info.addView(name);
        LinearLayout chips = PUi.row(a);
        for (String s : new String[] {db.series(x), db.type(x)}) {
            if (s == null) continue;
            TextView ch = PUi.chip(a, s);
            LinearLayout.LayoutParams clp = PUi.wrap();
            if (chips.getChildCount() > 0) clp.setMarginStart(PUi.dp(a, 8));
            chips.addView(ch, clp);
        }
        if (chips.getChildCount() > 0) PUi.add(info, chips, 8);

        LinearLayout uses = PUi.add(info, PUi.card(a), 14);
        uses.addView(PUi.section(a, "Em " + game));
        List<String> u = db.usesIn(titleId, id);
        if (u.isEmpty()) PUi.add(uses, PUi.body(a, "A AmiiboAPI não lista uso dele neste jogo. O jogo ainda pode aceitar."), 6);
        for (String s : u) PUi.add(uses, PUi.body(a, s.endsWith(".") ? s : s + "."), 6);

        LinearLayout data = PUi.add(info, PUi.card(a), 12);
        data.addView(PUi.section(a, "Dados de jogo nele"));
        boolean has = own != null && AmiiboStore.hasData(own, titleId), keeps = db.keepsData(titleId, id);
        boolean fromFile = own != null && !has && AmiiboStore.dumpData(own);
        String words = has ? game + " guarda dados neste amiibo."
                : fromFile ? "Ele veio com dados de jogo no arquivo. " + game + " lê os dados quando usa os mesmos, como num console."
                : own == null ? (keeps ? game + " guarda dados num amiibo. Começa quando você colocar este." : game + " não guarda dados num amiibo.")
                : game + " não guarda dados neste amiibo.";
        if (own != null && !has && !fromFile && own.encryptedDump())
            words += " O arquivo estava criptografado, então os dados de jogo da figura ficaram para trás. Uma cópia sem criptografia traz esses dados.";
        PUi.add(data, PUi.body(a, words), 6);
        if (own != null) {
            View reset = PUi.button(a, "Zerar dados do jogo", PUi.Kind.TONAL, Feel.button(v -> resetData(a, own)));
            reset.setEnabled(has);
            reset.setAlpha(has ? 1f : 0.45f);
            PUi.add(data, reset, 12, PUi.wrap());
        }
        if (own != null) {
            long[] p = AmiiboStore.placedIn(own, titleId);
            String from = own.imported() ? "Seu, importado de " + (own.file.isEmpty() ? "um arquivo" : own.file) + "." : "Seu, escolhido na lista.";
            String placed = p[0] == 0 ? " Ainda não colocado neste jogo." : " Colocado " + (p[0] == 1 ? "once" : p[0] + " vezes") + " neste jogo, a última vez em "
                    + DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(p[1])) + ".";
            PUi.add(info, PUi.small(a, from + placed), 12);
        }
        PUi.add(body, top, 8);

        List<String> others = new ArrayList<>();
        for (String t : db.titles(id)) if (!t.equalsIgnoreCase(titleId) && db.gameName(t) != null && !others.contains(db.gameName(t))) others.add(db.gameName(t));
        if (!others.isEmpty()) {
            PUi.add(body, PUi.section(a, "Também usado por"), 22);
            LinearLayout wrap = new LinearLayout(a);
            wrap.setOrientation(LinearLayout.VERTICAL);
            PUi.add(body, wrap, 8);
            TextView list = PUi.body(a, String.join(", ", others) + ".");
            list.setTextColor(PUi.col(a, R.color.pn_text_2));
            wrap.addView(list);
        }
        if (own != null) {
            View remove = PUi.button(a, "Tirar dos seus", PUi.Kind.QUIET, Feel.button(v -> removeOwn(a, own, x)));
            PUi.add(body, remove, 22, PUi.wrap());
        }
        body.post(() -> { View f = body.findFocus(); if (f == null) pic.requestFocus(); });
    }

    private static void resetData(Activity a, AmiiboStore.Own o) {
        AlertDialog d = PUi.sheet(a, "Zerar os dados do jogo?", PUi.body(a, game + " começa do zero com este amiibo, como na primeira vez. Outros jogos mantêm os dados deles."))
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Voltar ao padrão", Feel.confirm((x, w) -> {
                    try { AmiiboStore.reset(o, titleId); dev.peanuts.ui.Toasts.makeText(a, "Dados do jogo zerados.", Toast.LENGTH_SHORT).show(); }
                    catch (IOException e) { dev.peanuts.ui.Toasts.makeText(a, "Os dados do jogo não foram zerados: o armazenamento do app recusou. Tente de novo.", Toast.LENGTH_LONG).show(); }
                    build();
                })).create();
        Feel.dialog(d);
        d.show();
    }

    private static void removeOwn(Activity a, AmiiboStore.Own o, AmiiboDb.Amiibo x) {
        AlertDialog d = PUi.sheet(a, "Tirar " + x.title() + "?", PUi.body(a, "Ele sai dos seus com os dados de todos os jogos. O arquivo de onde veio fica onde está."))
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Tirar", Feel.confirm((y, w) -> {
                    try { AmiiboStore.remove(o); detail = null; }
                    catch (IOException e) { dev.peanuts.ui.Toasts.makeText(a, "Não foi tirado: o armazenamento do app recusou. Tente de novo.", Toast.LENGTH_LONG).show(); }
                    build();
                })).create();
        Feel.dialog(d);
        d.show();
    }

    // ---- Import ----

    private static void importSheet(Activity a) {
        Sheet.Body box = new Sheet.Body(a);
        AlertDialog[] d = new AlertDialog[1];
        box.text("Os seus próprios amiibo, deste aparelho. O app lê qual amiibo é cada arquivo; não precisa de chaves e nunca baixa nenhum.");
        PUi.Setting files = new PUi.Setting(a, "", "Arquivos", Feel.row(v -> { d[0].dismiss(); pick(a, false); })).value("Arquivos .bin, ou ZIP com eles").chevron(a);
        Icons.tile((TextView) files.view.getChildAt(0), "list");
        box.row(files.view);
        PUi.Setting folder = new PUi.Setting(a, "", "Uma pasta", Feel.row(v -> { d[0].dismiss(); pick(a, true); })).value("Todos os .bin dela e das pastas dentro").chevron(a);
        Icons.tile((TextView) folder.view.getChildAt(0), "folder");
        box.row(folder.view);
        d[0] = PUi.sheet(a, "Importar amiibo", box).setNegativeButton("Cancelar", null).create();
        Feel.dialog(d[0]);
        d[0].show();
    }

    private static void pick(Activity a, boolean folder) {
        Intent i = folder ? new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                : new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"));   // the storage, not Recent (a .bin is no media)
        try { waiting = true; a.startActivityForResult(i, folder ? REQ_FOLDER : REQ_FILES); }
        catch (android.content.ActivityNotFoundException e) { waiting = false; dev.peanuts.ui.Toasts.makeText(a, "Este aparelho não tem seletor de arquivos.", Toast.LENGTH_LONG).show(); }
    }

    /** MainActivity.onActivityResult (through LibrarySettings.result): the files or the folder picked for Import; true when it was this page's */
    public static boolean result(Activity a, int request, int result, Intent data) {
        if (request != REQ_FILES && request != REQ_FOLDER || !waiting) return false;
        waiting = false;
        if (result != Activity.RESULT_OK || data == null) return true;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return true;
        // a folder of many files is read one by one through Android's picker: seconds with nothing on screen until the toast. A sheet with the
        // sliding bar shows meanwhile; Back hides it, and the import goes on to its toast
        Sheet.Body box = new Sheet.Body(a);
        box.text("Lendo os amiibo que você escolheu.");
        android.widget.ProgressBar bar = dev.peanuts.ui.Strip.card(a);
        bar.setIndeterminate(true);
        box.group(bar);
        AlertDialog wait = PUi.sheet(a, "Importar", box).create();
        wait.show();
        new Thread(() -> {
            AmiiboImport.Result r = request == REQ_FOLDER ? AmiiboFiles.folder(a, uris.get(0)) : AmiiboFiles.files(a, uris);
            a.runOnUiThread(() -> {
                if (wait.isShowing() && !a.isDestroyed()) wait.dismiss();
                dev.peanuts.ui.Toasts.makeText(a, r.words(), Toast.LENGTH_LONG).show(); query = ""; detail = null; build();
            });
        }, "peanuts-amiibo-import").start();
        return true;
    }

    // ----

    static Set<String> ids(List<AmiiboDb.Amiibo> l) { Set<String> s = new HashSet<>(); for (AmiiboDb.Amiibo x : l) s.add(x.id); return s; }

    static String count(int n, String one, String many) { return n + " " + (n == 1 ? one : many); }
}
