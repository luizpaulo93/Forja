package dev.peanuts.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.peanuts.touch.Colors;
import dev.peanuts.touch.ControllerSettings;
import dev.peanuts.touch.PressFeel;
import dev.peanuts.touch.ControlsDoc;
import dev.peanuts.touch.GameLayouts;
import dev.peanuts.touch.KitLayouts;
import dev.peanuts.touch.Pnc;
import dev.peanuts.touch.SkinZip;
import dev.peanuts.ui.Icons;
import dev.peanuts.ui.PUi;

/**
 * Settings › Controls › On-screen controller, for all games: a preview of the layout a game gets on this screen (TouchControls.withoutHost, laid out for the
 * game's landscape window and drawn smaller; a touch lights the control), then the rows. Layout: Edit layout (TouchEditor, the editor without a game: the
 * layout for all games), Games with their own layout (each one's pref "layout@<title ID>", GameLayouts; opening one resets it), Buttons shown, and the
 * editor's Snap to grid and Grid size. Share: Export and Import of the layout for all games (a .pnc file, or a RetroArch overlay). Show: Auto / On / Off and
 * the show / hide button. Look: Size, Opacity, Fit to screen, Spacing and offset (for landscape and portrait), Colors (TouchColors) and Skin (TouchSkins). Feel: Vibrate on
 * press, the sticks. Every row is kept at once in the touch_controls prefs, for every game (commit: a game's process reads them); the defaults are
 * ControllerSettings'. The in-game quick menu keeps Show, Opacity, Size and Edit layout (SidePanel.controls).
 */
public final class TouchPage extends Activity {
    private static final int SLIDER_STEP = 5;
    private static final int EXPORT = 1, IMPORT = 2, BACKDROP = 3;
    private PUi.Setting backdropRow;
    private static final String[][] SHIFT_WORDS = {{"Espaço na horizontal", "Mais perto", "Mais longe"}, {"Espaço na vertical", "Mais perto", "Mais longe"},
            {"Deslocamento na horizontal", "Esquerda", "Direita"}, {"Deslocamento na vertical", "Cima", "Baixo"}};

    private TouchControls preview;
    private PUi.Setting shownRow, gamesRow, colorsRow, skinRow, feelRow;
    private String titleId;   // one game's page (its game page's Controls): its own settings, else null for every game
    private final java.util.List<Runnable> sliders = new java.util.ArrayList<>();   // each slider reads its pref again (back on the page, after Import)

    static void open(Activity a) { a.startActivity(new Intent(a, TouchPage.class)); }
    /** The page for one game: what is set here is that game's own (pref "<key>@<title ID>"); what is not stays as for every game */
    static void open(Activity a, String titleId, String name) { a.startActivity(new Intent(a, TouchPage.class).putExtra("title_id", titleId).putExtra("name", name)); }

    private SharedPreferences prefs() { return Prefs.open(this, "touch_controls"); }

    /** The game page's On-screen controller row: whether the game has settings or a layout of its own */
    static String gameLabel(Activity a, String titleId) {
        java.util.Map<String, ?> all = Prefs.open(a, "touch_controls").getAll();
        boolean settings = !ControllerSettings.owned(all.keySet(), titleId).isEmpty(), layout = all.containsKey(GameLayouts.key(titleId));
        return settings && layout ? "Ajustes e layout próprios" : settings ? "Ajustes próprios" : layout ? "Layout próprio" : "Como em todos os jogos";
    }
    /** Where a row writes: the game's own pref on a game's page, else every game's */
    private String k(String key) { return ControllerSettings.gameKey(key, titleId); }
    /** Where a row reads: the game's own pref when it has one, else every game's */
    private String r(String key) { return ControllerSettings.own(prefs().getAll().keySet(), key, titleId); }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(PUi.col(this, R.color.pn_bg));
        frame.addView(new PeanutBackgroundView(this), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        LinearLayout content = PUi.page(this, frame, 900);
        titleId = getIntent().getStringExtra("title_id");
        String name = getIntent().getStringExtra("name");
        content.addView(titleId == null ? PUi.header(this, PUi.back(this, v -> finish()), "Controle na tela", "Para todos os jogos", null)
                : PUi.header(this, PUi.back(this, v -> finish()), "Controle na tela", name != null ? name + ": ajustes próprios" : "Ajustes próprios deste jogo", null));
        preview = TouchControls.withoutHost(this);
        if (titleId != null) preview.setGame(titleId);
        preview.onLaidOut = () -> preview.post(() -> shownRow.value(ControllerSettings.shownLabel(preview.laidOut())));   // after the layout pass it runs in
        preview.onTap = () -> { if (!oldLayoutWaits()) TouchEditor.open(this, titleId); };   // full screen: edit, or Try the controls there
        View box = previewBox(this, preview);
        PUi.add(content, box, 8, (LinearLayout.LayoutParams) box.getLayoutParams());   // its own params: centred
        PUi.add(content, PUi.small(this, "Toque na prévia para editar e testar os botões em tela cheia."), 6);

        LinearLayout layout = card(content, "Layout");
        layout.addView(row("touch-controls", "Editar layout", titleId == null ? "Para todos os jogos. O layout próprio de um jogo é editado na página dele ou no jogo." : "O layout próprio deste jogo. A primeira mudança parte do layout de todos os jogos.",
                v -> { if (!oldLayoutWaits()) TouchEditor.open(this, titleId); }).chevron(this).view);
        if (titleId == null) {
            gamesRow = row("game", "Jogos com layout próprio", null, v -> games()).chevron(this);
            layout.addView(gamesRow.view);
        }
        shownRow = row("buttons", "Botões mostrados", null, v -> { if (!oldLayoutWaits()) preview.buttons(() -> {}); }).chevron(this);
        layout.addView(shownRow.view);
        if (titleId == null) {   // the editor's grid, for every game
            layout.addView(toggle("view-covers", "Encaixar na grade", "Um botão movido para na grade", "grid", ControllerSettings.GRID).view);
            PUi.Setting grid = row("display", "Tamanho da grade", prefs().getInt("grid_size", ControllerSettings.GRID_DP) + " dp", null).chevron(this);
            grid.view.setOnClickListener(v -> {
                int[] sizes = ControllerSettings.GRID_SIZES;
                String[] names = new String[sizes.length];
                int at = 0, now = prefs().getInt("grid_size", ControllerSettings.GRID_DP);
                for (int k = 0; k < sizes.length; k++) { names[k] = sizes[k] + " dp"; if (sizes[k] == now) at = k; }
                new dev.peanuts.ui.Sheet(this).setTitle("Tamanho da grade").setSingleChoiceItems(names, at, (d, w) -> {
                    prefs().edit().putInt("grid_size", sizes[w]).commit();
                    grid.value(names[w]);
                    d.dismiss();
                }).setNegativeButton("Cancelar", null).show();
            });
            layout.addView(grid.view);
            backdropRow = row("picture", "Fundo do editor", backdropLabel(), v -> backdrop()).chevron(this);   // under the editor and the preview
            layout.addView(backdropRow.view);

            LinearLayout share = card(content, "Compartilhar");   // the file holds everything of the controller (Pnc)
            share.addView(row("share", "Exportar layout", "Os layouts de todos os jogos e de cada um, as cores, os ajustes e os visuais em uso, num arquivo .pnc", v -> startActivityForResult(
                    new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream")   // not JSON: the name keeps .pnc
                            .putExtra(Intent.EXTRA_TITLE, TouchColors.layout(this).name + ".pnc"), EXPORT)).view);
            share.addView(row("download", "Importar layout", "Um arquivo .pnc, um perfil ou visual do ARMSX2, um overlay do RetroArch ou um visual (.zip); escolha um perfil e o visual dele juntos", v -> startActivityForResult(
                    new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), IMPORT)).view);
        }

        LinearLayout show = card(content, "Mostrar");
        PUi.Setting mode = row("eye", "Mostrar", modeLabel(TouchControls.mode(this, titleId)), null).chevron(this);
        mode.view.setOnClickListener(v -> new dev.peanuts.ui.Sheet(this).setTitle("Mostrar")
                .setSingleChoiceItems(TouchControls.MODE_NAMES, TouchControls.mode(this, titleId), (d, w) -> { prefs().edit().putInt(k("mode"), w).commit(); mode.value(modeLabel(w)); d.dismiss(); })
                .setNegativeButton("Cancelar", null).show());
        show.addView(mode.view);
        PUi.Setting after = row("clock", "Esconder sem toque depois de", afterLabel(prefs().getInt(r("hide_after"), ControllerSettings.HIDE_AFTER)), null).chevron(this);
        after.view.setOnClickListener(v -> {
            int[] secs = dev.peanuts.touch.AutoHide.AFTER;
            String[] names = new String[secs.length];
            int at = 0, now = prefs().getInt(r("hide_after"), ControllerSettings.HIDE_AFTER);
            for (int k = 0; k < secs.length; k++) { names[k] = secs[k] == 0 ? "Desligado" : secs[k] + " s"; if (secs[k] == now) at = k; }
            new dev.peanuts.ui.Sheet(this).setTitle("Esconder sem toque depois de").setSingleChoiceItems(names, at, (d, w) -> {
                prefs().edit().putInt(k("hide_after"), secs[w]).commit();
                after.value(afterLabel(secs[w]));
                d.dismiss();
            }).setNegativeButton("Cancelar", null).show();
        });
        show.addView(after.view);
        PUi.Setting button = toggle("eye", "Botão mostrar / esconder", "O botão pequeno em cima, no centro, que esconde os botões", "button", ControllerSettings.BUTTON);
        button.toggle.setOnCheckedChangeListener((b, on) -> { prefs().edit().putBoolean(k("button"), on).commit(); Icons.tile(tile(button), on ? "eye" : "eye-off"); preview.reload(); });
        Icons.tile(tile(button), button.toggle.isChecked() ? "eye" : "eye-off");
        show.addView(button.view);

        LinearLayout look = card(content, "Aparência");
        look.addView(slider("scale", "Tamanho", "scale", ControllerSettings.SIZE, ControllerSettings.SIZE_LO, ControllerSettings.SIZE_HI));
        look.addView(slider("layers", "Opacidade", "opacity", ControllerSettings.OPACITY, 10, 100));
        look.addView(toggle("aspect", "Ajustar à tela", "Diminui os botões numa tela baixa", "fit", ControllerSettings.FIT).view);
        if (titleId == null) {   // the spacing and the colours are for every game
            look.addView(row("aim", "Espaço e deslocamento", "Deitado e em pé", v -> spacing()).chevron(this).view);
            colorsRow = row("prism", "Cores", null, v -> TouchColors.open(this)).chevron(this);
            look.addView(colorsRow.view);
        }
        skinRow = row("picture", "Visual", null, v -> TouchSkins.open(this, titleId, name)).chevron(this);   // for all games, or this game's own
        look.addView(skinRow.view);

        LinearLayout feel = card(content, "Sensação");
        feel.addView(toggle("haptics", "Vibrar ao apertar", null, "haptics", ControllerSettings.HAPTICS).view);
        feelRow = row("haptics", "Vibração", feelLabel(), v -> pressFeel()).chevron(this);
        feel.addView(feelRow.view);
        feel.addView(slider("haptics", "Força da vibração", PressFeel.STRENGTH, PressFeel.STRENGTH_DEFAULT, 10, 100));
        feel.addView(toggle("beside", "Toque ao lado dos botões", "Vai para a tela de toque do jogo", "beside", ControllerSettings.BESIDE).view);
        feel.addView(stickRow(false));
        feel.addView(stickRow(true));
        feel.addView(toggle("controller", "Inverter direcional direito: cima / baixo", "Cima olha para baixo nos jogos", "invert_y", ControllerSettings.INVERT).view);
        feel.addView(toggle("controller", "Inverter direcional direito: esquerda / direita", "Esquerda olha para a direita nos jogos", "invert_x", ControllerSettings.INVERT).view);
        feel.addView(slider("motion", "Sensibilidade ao deslizar", "swipe", ControllerSettings.SWIPE, 25, 300));

        if (titleId != null) {   // a game's page: its own settings go, every game's stay
            LinearLayout reset = card(content, "Este jogo");
            reset.addView(row("undo", "Usar os ajustes de todos os jogos", "Tira o que foi definido aqui para este jogo; o layout próprio fica", v -> PUi.confirmDanger(this, "Usar os ajustes de todos os jogos?",
                    "Tudo o que foi definido nesta página para este jogo sai, e ele volta a usar os ajustes gerais. O layout próprio fica (Editar layout, Voltar ao padrão).", "Usar", () -> {
                        SharedPreferences.Editor e = prefs().edit();
                        for (String own : ControllerSettings.owned(prefs().getAll().keySet(), titleId)) e.remove(own);
                        e.commit();
                        recreate();
                    })).chevron(this).view);
            PadFocus.watch(getWindow());
            return;
        }

        LinearLayout reset = card(content, "Voltar ao padrão");
        reset.addView(row("undo", "Voltar os botões ao padrão", "Tamanho, opacidade, ajuste, vibração e espaço voltam ao padrão; o layout fica", v -> PUi.confirmDanger(this, "Voltar os botões ao padrão?",
                "Tamanho, Opacidade, Ajustar à tela, Vibrar ao apertar e Espaço e deslocamento voltam ao padrão, em todos os jogos. O layout, Mostrar e a grade ficam.", "Voltar ao padrão", this::resetSettings)).chevron(this).view);
        PadFocus.watch(getWindow());
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        String msg = getIntent().getStringExtra("import_toast");
        if (msg != null) {
            getIntent().removeExtra("import_toast");
            getWindow().getDecorView().post(() -> {
                if (!isDestroyed() && !isFinishing()) dev.peanuts.ui.Toasts.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
            });
        }
    }

    /** What may have changed since the rows were built (the editor, Colors, a game's quick menu, Import): read again */
    private void refresh() {
        preview.reload();
        preview.setBackdrop(EditorBackdrop.load(this, titleId));   // a game played since may have left a newer frame
        if (backdropRow != null) backdropRow.value(backdropLabel());
        if (gamesRow != null) gamesRow.value(gamesLabel(GameLayouts.games(prefs().getAll()).size()));   // a game may have made its own since
        if (colorsRow != null) colorsRow.value(Colors.name(TouchColors.look(this)));
        skinRow.value(TouchSkins.label(this, titleId));
        feelRow.value(feelLabel());
        for (Runnable s : sliders) s.run();
    }

    /** Left stick / Right stick: Fixed, Floating, Hidden (and Swipe for the right one), for every game; the line under it says what the mode does */
    private View stickRow(boolean right) {
        int count = right ? 4 : 3;
        String[] names = java.util.Arrays.copyOf(TouchControls.STICK_NAMES, count);
        PUi.Setting row = row("controller", right ? "Direcional direito" : "Direcional esquerdo", null, null).chevron(this);
        Runnable value = () -> row.value(stickLabel(StickFloat.mode(stickNow(right))));
        value.run();
        row.view.setOnClickListener(v -> new dev.peanuts.ui.Sheet(this).setTitle(right ? "Direcional direito" : "Direcional esquerdo")
                .setSingleChoiceItems(names, StickFloat.mode(stickNow(right)), (d, w) -> {
                    if (titleId == null) TouchControls.stickMode(this, right, StickFloat.MODES[w]);
                    else prefs().edit().putString(k(right ? "stick_r" : "stick_l"), StickFloat.MODES[w]).commit();   // a game's own: over any layout's mode
                    value.run(); preview.reload(); d.dismiss();
                })
                .setNegativeButton("Cancelar", null).show());
        return row.view;
    }

    /** A stick's mode as this page shows it: the game's own, else every game's */
    private String stickNow(boolean right) {
        String own = titleId == null ? null : prefs().getString(k(right ? "stick_r" : "stick_l"), null);
        return own != null ? own : TouchControls.stickMode(this, right);
    }

    /** A stick mode's value: what it does */
    private static String stickLabel(int m) {
        return m == StickFloat.FLOATING ? "Flutuante: vem até o seu polegar quando está perto" : m == StickFloat.HIDDEN ? "Escondido: em qualquer lugar da metade dele, desenhado sob o polegar"
                : m == StickFloat.SWIPE ? "Deslizar: vira a câmera quando você desliza na metade dele" : "Fixo: onde está desenhado";
    }

    /** Games with their own layout's value: how many */
    private static String gamesLabel(int n) { return n == 0 ? "Nenhum" : n == 1 ? "1 jogo" : n + " jogos"; }

    /** Games with their own layout: each by name; open one to reset it, so it uses the layout for all games again */
    private void games() {
        java.util.List<String> ids = new java.util.ArrayList<>(GameLayouts.games(prefs().getAll()));
        if (ids.isEmpty()) {
            new dev.peanuts.ui.Sheet(this).setTitle("Jogos com layout próprio")
                    .setMessage("Nenhum ainda. Num jogo, Editar layout muda primeiro o layout próprio dele.").setPositiveButton("OK", null).show();
            return;
        }
        String[] names = new String[ids.size()];
        for (int k = 0; k < names.length; k++) names[k] = dev.peanuts.build.BuildLogShare.gameName(this, ids.get(k));
        new dev.peanuts.ui.Sheet(this).setTitle("Jogos com layout próprio")
                .setItems(names, (d, k) -> Ui.confirmDanger(this, "Voltar ao padrão o layout de " + names[k] + "?", "Ele volta a usar o layout de todos os jogos.", "Voltar ao padrão", () -> {
                    prefs().edit().remove(GameLayouts.key(ids.get(k))).commit();   // only that game's own layout
                    gamesRow.value(gamesLabel(GameLayouts.games(prefs().getAll()).size()));
                }))
                .setNegativeButton("Fechar", null).show();
    }

    /** Reset the controls: the Look and Feel rows back to ControllerSettings' defaults (their prefs removed), the layout untouched; the page is built again to show them */
    private void resetSettings() {
        SharedPreferences.Editor e = prefs().edit().remove("scale").remove("opacity").remove("fit").remove("haptics").remove(PressFeel.FEEL).remove(PressFeel.STRENGTH).putBoolean("large_size", true);   // your own vibration stays
        for (String shift : ControllerSettings.SHIFTS) e.remove(ControllerSettings.shiftKey(shift, true)).remove(ControllerSettings.shiftKey(shift, false));
        e.commit();
        recreate();
    }

    /** A layout moved in groups by an earlier version moves over in the first game, where the picture's place is known: editing here would keep it for a guessed picture */
    private boolean oldLayoutWaits() {
        if (!preview.legacyPending()) return false;
        new dev.peanuts.ui.Sheet(this).setTitle("Primeiro abra um jogo")
                .setMessage("Os botões que você moveu numa versão anterior passam para o layout novo na primeira vez que um jogo rodar. Edite o layout depois disso.")
                .setPositiveButton("OK", null).show();
        return true;
    }

    /** Hide after no touch's value */
    private static String afterLabel(int s) { return s <= 0 ? "Desligado" : "Depois de " + s + " s. Toque na tela para trazer de volta"; }

    /** Show's value: what each choice does */
    private static String modeLabel(int m) {
        return m == TouchControls.MODE_AUTO ? "Automático: some quando você usa um controle e volta quando ele desconecta"
                : m == TouchControls.MODE_ON ? "Ligado: também quando você usa um controle" : "Desligado: nunca aparece";
    }

    /** The preview: the controls laid out for the game's window in landscape (so for the layout a game gets), drawn smaller, at most 480 dp wide */
    static View previewBox(Activity a, TouchControls preview) {
        android.graphics.Rect b = a.getWindowManager().getMaximumWindowMetrics().getBounds();
        int gameW = Math.max(b.width(), b.height()), gameH = Math.min(b.width(), b.height());
        preview.setPivotX(0);
        preview.setPivotY(0);
        FrameLayout box = new FrameLayout(a) {
            @Override protected void onMeasure(int ws, int hs) {
                int w = Math.min(MeasureSpec.getSize(ws), PUi.dp(getContext(), 480));
                float s = w / (float) gameW;
                preview.setScaleX(s);
                preview.setScaleY(s);
                super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.round(gameH * s), MeasureSpec.EXACTLY));
            }
        };
        box.setContentDescription("Prévia do controle na tela");
        box.setBackground(PUi.round(Color.BLACK, PUi.dp(a, 12), 0, 0));
        box.setClipToOutline(true);
        box.addView(preview, new FrameLayout.LayoutParams(gameW, gameH));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        box.setLayoutParams(lp);
        return box;
    }

    // ---- Rows ----
    private LinearLayout card(LinearLayout content, String label) { return card(this, content, label); }
    static LinearLayout card(Activity a, LinearLayout content, String label) {
        PUi.add(content, PUi.section(a, label), PUi.SECTION_GAP);
        return PUi.add(content, PUi.listCard(a), 8);
    }

    private static TextView tile(PUi.Setting s) { return (TextView) s.view.getChildAt(0); }

    /** A row with its Peanuts icon, its title and the line under it */
    private PUi.Setting row(String icon, String title, String line, View.OnClickListener l) { return row(this, icon, title, line, l); }
    static PUi.Setting row(Activity a, String icon, String title, String line, View.OnClickListener l) {
        PUi.Setting s = new PUi.Setting(a, "", title, l).value(line);
        Icons.tile(tile(s), icon);
        return s;
    }

    /** A row with a switch, kept in the pref key at once; the whole row flips it */
    private PUi.Setting toggle(String icon, String title, String line, String key, boolean dflt) {
        PUi.Setting s = row(icon, title, line, null);
        s.toggle(this, prefs().getBoolean(r(key), dflt), (b, on) -> { prefs().edit().putBoolean(k(key), on).commit(); preview.reload(); });
        s.view.setOnClickListener(v -> s.toggle.toggle());
        return s;
    }

    /** A row with a slider under it, lo to hi % in steps of 5, kept in the float pref key at once (a fraction) */
    private View slider(String icon, String title, String key, float dflt, int lo, int hi) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        PUi.Setting s = row(icon, title, null, null);
        s.view.setClickable(false);
        s.view.setFocusable(false);
        SeekBar sb = new SeekBar(this);
        sb.setMax((hi - lo) / SLIDER_STEP);
        sb.setProgress(Math.round((prefs().getFloat(r(key), dflt) * 100 - lo) / SLIDER_STEP));
        sb.setContentDescription(title);
        Runnable value = () -> s.value((lo + sb.getProgress() * SLIDER_STEP) + " %");
        value.run();
        sliders.add(() -> sb.setProgress(Math.round((prefs().getFloat(r(key), dflt) * 100 - lo) / SLIDER_STEP)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) {
                value.run();
                if (!user) return;
                prefs().edit().putFloat(k(key), (lo + v * SLIDER_STEP) / 100f).commit();
                preview.reload();
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        box.addView(s.view);
        int p = PUi.dp(this, 8);
        sb.setPadding(sb.getPaddingLeft() + p, sb.getPaddingTop(), sb.getPaddingRight() + p, sb.getPaddingBottom() + p);
        box.addView(sb);
        return box;
    }

    // ---- Vibration (PressFeel): the phone's key tap, a preset or your own; each choice plays at once ----
    private String feelLabel() {
        String f = PressFeel.preset(prefs().getString(r(PressFeel.FEEL), PressFeel.SYSTEM));
        java.util.List<PressFeel.Step> steps = PressFeel.steps(f, ownSteps());
        String s = PressFeel.CUSTOM.equals(f) ? "A sua: " + PressFeel.describe(steps) : PressFeel.name(f);
        int way = PressHaptics.way(PressHaptics.vibrator(this), steps);
        return way == PressHaptics.PREDEFINED ? s + ". Este aparelho faz cada passo como um toque diferente; a Força da vibração não muda isso"
                : way == PressHaptics.PULSES ? s + ". Este aparelho faz cada passo como um pulso curto" : s;
    }

    private String ownSteps() { return prefs().getString(r(PressFeel.OWN), null); }

    /** One press as it would feel now, with the Vibration strength set */
    private void tryFeel(java.util.List<PressFeel.Step> steps) {
        PressHaptics h = new PressHaptics(getWindow().getDecorView());
        h.set(steps, prefs().getFloat(r(PressFeel.STRENGTH), PressFeel.STRENGTH_DEFAULT));
        h.play();
    }

    private void pressFeel() {
        new dev.peanuts.ui.Sheet(this).setTitle("Vibração")   // no message: a message hides the list
                .setSingleChoiceItems(PressFeel.PRESET_NAMES, PressFeel.index(prefs().getString(r(PressFeel.FEEL), PressFeel.SYSTEM)), (d, k) -> {
                    if (PressFeel.CUSTOM.equals(PressFeel.PRESETS[k])) { d.dismiss(); ownFeel(); return; }
                    prefs().edit().putString(k(PressFeel.FEEL), PressFeel.PRESETS[k]).commit();
                    tryFeel(PressFeel.steps(PressFeel.PRESETS[k], null));
                    feelRow.value(feelLabel());
                    preview.reload();
                }).setPositiveButton("Pronto", null).show();
    }

    /** Your own: up to PressFeel.MAX_STEPS steps, each a kind, its strength and (after the first) the wait before it; Try it plays them, Save keeps them */
    private void ownFeel() {
        java.util.List<int[]> steps = new java.util.ArrayList<>();   // {kind, strength, wait}
        for (PressFeel.Step s : PressFeel.steps(PressFeel.CUSTOM, ownSteps())) steps.add(new int[] {s.kind, s.strength, s.wait});
        dev.peanuts.ui.Sheet.Body box = new dev.peanuts.ui.Sheet.Body(this);
        java.util.function.Supplier<java.util.List<PressFeel.Step>> made = () -> {
            java.util.List<PressFeel.Step> out = new java.util.ArrayList<>();
            for (int[] s : steps) out.add(new PressFeel.Step(s[0], s[1], out.isEmpty() ? 0 : s[2]));
            return out;
        };
        String[] strengths = new String[10], waits = new String[PressFeel.MAX_WAIT / 20 + 1];
        for (int i = 0; i < strengths.length; i++) strengths[i] = (i + 1) * 10 + " %";
        for (int i = 0; i < waits.length; i++) waits[i] = i * 20 + " ms";
        Runnable[] build = new Runnable[1];
        build[0] = () -> {
            box.removeAllViews();
            box.text("Até " + PressFeel.MAX_STEPS + " passos, um depois do outro a cada toque. O motor do seu aparelho decide a sensação de cada tipo.");
            for (int i = 0; i < steps.size(); i++) {
                int[] s = steps.get(i);
                int at = i;
                box.group(dev.peanuts.ui.Sheet.heading(this, "Etapa " + (i + 1)));
                PUi.Setting kind = row("haptics", "Tipo", PressFeel.KIND_NAMES[s[0]], null);
                kind.view.setOnClickListener(v -> new dev.peanuts.ui.Sheet(this).setTitle("Etapa " + (at + 1)).setSingleChoiceItems(PressFeel.KIND_NAMES, s[0], (d, w) -> {
                    s[0] = w; kind.value(PressFeel.KIND_NAMES[w]); d.dismiss(); tryFeel(made.get());
                }).setNegativeButton("Cancelar", null).show());
                box.row(kind.view);
                box.under(dev.peanuts.ui.Sheet.slider(this, "Força", strengths, Math.max(0, Math.min(9, Math.round(s[1] / 10f) - 1)), null, null, w -> s[1] = (w + 1) * 10));
                if (i > 0) box.under(dev.peanuts.ui.Sheet.slider(this, "Espera antes dele", waits, Math.min(waits.length - 1, s[2] / 20), null, null, w -> s[2] = w * 20));
                if (steps.size() > 1) box.row(row("trash", "Tirar o passo " + (i + 1), null, v -> { steps.remove(at); build[0].run(); }).view);
            }
            if (steps.size() < PressFeel.MAX_STEPS) box.row(row("add", "Adicionar um passo", null, v -> { steps.add(new int[] {0, 100, 40}); build[0].run(); }).view);
            box.row(row("haptics", "Testar", null, v -> tryFeel(made.get())).view);
        };
        build[0].run();
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(box);
        new dev.peanuts.ui.Sheet(this).setTitle("A sua própria vibração").setView(scroll).setPositiveButton("Salvar", (d, w) -> {
            prefs().edit().putString(k(PressFeel.OWN), PressFeel.write(made.get())).putString(k(PressFeel.FEEL), PressFeel.CUSTOM).commit();
            feelRow.value(feelLabel());
            preview.reload();
        }).setNegativeButton("Cancelar", null).show();
    }

    // ---- Editor background (EditorBackdrop): the last game played, a picture of your own, or none ----
    private String backdropLabel() { return EditorBackdrop.NAMES[java.util.Arrays.asList(EditorBackdrop.MODES).indexOf(EditorBackdrop.mode(this))]; }

    private void backdrop() {
        int at = java.util.Arrays.asList(EditorBackdrop.MODES).indexOf(EditorBackdrop.mode(this));
        new dev.peanuts.ui.Sheet(this).setTitle("Fundo do editor")
                .setMessage("O que o editor de layout e a prévia mostram no lugar da imagem do jogo. A última imagem de um jogo fica guardada no aparelho quando você sai dele.")
                .setSingleChoiceItems(EditorBackdrop.NAMES, at, (d, k) -> {
                    d.dismiss();
                    if (EditorBackdrop.OWN.equals(EditorBackdrop.MODES[k]))
                        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), BACKDROP);
                    else { prefs().edit().putString(EditorBackdrop.PREF, EditorBackdrop.MODES[k]).commit(); refresh(); }
                }).setNegativeButton("Cancelar", null).show();
    }

    private void ownBackdrop(Uri uri) {
        new Thread(() -> {   // decoded and written off the page's thread
            boolean ok = EditorBackdrop.own(this, uri);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (ok) { prefs().edit().putString(EditorBackdrop.PREF, EditorBackdrop.OWN).commit(); refresh(); }
                else new dev.peanuts.ui.Sheet(this).setTitle("Não é uma imagem").setMessage("Nada foi mudado. Escolha uma imagem, por exemplo uma captura de tela.").setPositiveButton("OK", null).show();
            });
        }, "backdrop").start();
    }

    // ---- The file: the layout for all games, its colors, size and opacity ----
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == EXPORT && data.getData() != null) export(data.getData());
        if (req == BACKDROP && data.getData() != null) { ownBackdrop(data.getData()); return; }
        if (req != IMPORT) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) for (int k = 0; k < data.getClipData().getItemCount(); k++) uris.add(data.getClipData().getItemAt(k).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        if (!uris.isEmpty()) importFrom(uris);
    }

    /** Export: always our format (.pnc, Pnc): the layouts for all games and each game, the colors, the settings and the skins in use */
    private void export(Uri uri) {
        ControlsDoc all = TouchColors.layout(this);
        Map<String, ?> p = new LinkedHashMap<>(prefs().getAll());
        new Thread(() -> {   // the skins' pictures are read and written: not on the page's thread
            boolean ok = false;
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("no stream");
                Pnc.write(Pnc.collect(all, p, Skins.root(this), new File(EditorBackdrop.dir(this), "own.jpg")), out);   // with the editor's own background
                ok = true;
            } catch (IOException | SecurityException | IllegalArgumentException e) {
                android.util.Log.w("nxnative", "on-screen controls: export failed: " + e);
            }
            boolean done = ok;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (done) dev.peanuts.ui.Toasts.makeText(this, "Layout, cores e visuais exportados", android.widget.Toast.LENGTH_SHORT).show();   // the theme's note, as every screen
                else failed("O arquivo não foi escrito", "O seu controle está como estava. Escolha outro lugar e tente de novo.");
            });
        }, "controls-export").start();
    }

    /** Import: the picked files (Pnc.read) and their skins are read and checked before anything is kept; nothing changes when that fails, then a question */
    private void importFrom(List<Uri> uris) {
        String screen = preview.screen();
        float[] wh = preview.sizeInUnits();
        File root = Skins.root(this);
        new Thread(() -> {   // up to 64 MB a file, skins unpacked to check them: not on the page's thread
            Pnc.Bundle b = null;
            Map<String, SkinZip.Skin> skins = new LinkedHashMap<>();
            String why = null;
            try {
                List<Pnc.Input> in = new ArrayList<>();
                for (Uri u : uris) {
                    byte[] f = bytes(u);
                    if (f == null) {   // over Pnc.MAX_FILE: only an ARMSX2 backup (save states and all) is read, streamed for its touch profiles
                        try (InputStream s = getContentResolver().openInputStream(u)) { f = s == null ? null : Pnc.armsx2Backup(s); }
                        if (f == null) throw new IllegalArgumentException("É maior que " + (Pnc.MAX_FILE >> 20) + " MB: não é um arquivo de controle na tela.");
                    }
                    in.add(new Pnc.Input(fileName(u), f));
                }
                b = Pnc.read(in, screen, wh[0], wh[1]);
                room(root, b);
                synchronized (Skins.class) {   // the skins' .installing is shared with a kit's import (keep)
                    for (Map.Entry<String, Map<String, byte[]>> s : b.skins.entrySet()) {
                        SkinZip.Skin k = skin(root, s.getKey(), s.getValue());   // checked as the skin page checks one, then thrown away until the answer
                        SkinZip.discard(root);
                        skins.put(s.getKey(), k);
                        if (!k.unused.isEmpty()) b.left.add(k.name + "'s " + String.join(", ", k.unused));
                    }
                }
            } catch (IllegalArgumentException e) {
                why = e.getMessage();
            } catch (IOException | SecurityException e) {
                android.util.Log.w("nxnative", "on-screen controls: import failed: " + e);
                why = "Não foi possível ler.";
            }
            SkinZip.discard(root);
            Pnc.Bundle got = b;
            String w = why;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (w != null) failed("O arquivo não foi importado", w + " Nada foi mudado.");
                else ask(got, skins);
            });
        }, "controls-import").start();
    }

    /** A skin of a bundle unpacked into the skins' .installing and checked (SkinZip, Skins.check); throws IllegalArgumentException with the reason */
    private static SkinZip.Skin skin(File root, String key, Map<String, byte[]> files) throws IOException {
        try {
            SkinZip.Skin s = SkinZip.unpack(new ByteArrayInputStream(Pnc.skinZip(files)), root, key);
            Skins.check(new File(root, SkinZip.INSTALLING), s);
            return s;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("O visual " + key + " não pode ser usado: " + e.getMessage());
        }
    }

    /** What the import changes, asked before it is kept */
    private void ask(Pnc.Bundle b, Map<String, SkinZip.Skin> skins) {
        File root = Skins.root(this);
        String from = b.source.get("from"), title, yes = "Usar";
        StringBuilder m = new StringBuilder();
        if (b.whole) {
            title = "Trocar o seu layout e as cores?";
            yes = "Trocar";
            java.util.Set<String> games = new java.util.TreeSet<>(b.games.keySet());
            games.addAll(b.gameSettings.keySet());
            m.append("O layout de todos os jogos, as cores e os ajustes passam a ser os do arquivo");
            if (!games.isEmpty()) m.append(games.size() == 1 ? ", e também o layout e os ajustes próprios de um jogo" : ", e também os layouts e ajustes próprios de " + games.size() + " jogos");
            m.append(". Os outros jogos ficam com os deles.");
        } else if (b.layout != null && !b.screensOnly) {   // version 1
            title = "Trocar o seu layout e as cores?";
            yes = "Trocar";
            m.append("O layout de todos os jogos e as cores passam a ser os do arquivo. Jogos com layout próprio ficam com o deles.");
        } else if (b.layout != null) {
            boolean ra = "RetroArch".equals(from);
            title = ra ? "Usar o layout do RetroArch?" : "Usar o " + from + " perfil?";
            m.append("O layout de todos os jogos nesta tela passa a ter os ").append(ra ? "overlay's " : "profile's ").append(b.taken)
                    .append(" botões; os que ele não tem ficam escondidos. As cores, outras telas e os jogos com layout próprio ficam.");
        } else {
            title = skins.size() == 1 ? "Usar o visual " + skins.values().iterator().next().name + "?" : "Usar estes visuais?";
            m.append("Ele fica guardado neste aparelho e vale para todos os jogos.");
        }
        List<String> names = new ArrayList<>();
        for (SkinZip.Skin s : skins.values()) names.add(s.name);
        if (b.layout != null && !skins.isEmpty()) m.append(b.whole ? " Os visuais dele vêm junto: " + String.join(", ", names) + "." : " O visual dele " + String.join(", ", names) + " fica guardado neste aparelho e vale para todos os jogos.");
        for (SkinZip.Skin s : skins.values()) {
            SkinZip.Skin old = SkinZip.installed(root, s.folder) ? SkinZip.load(root, s.folder) : null;
            if (old != null) m.append(" O visual ").append(old.name).append(" deste aparelho é trocado.");
        }
        List<String> designs = Pnc.replacedDesigns(b, prefs().getAll());
        if (!designs.isEmpty()) m.append(designs.size() == 1 ? " O seu desenho " + designs.get(0) + " é trocado pelo do arquivo." : " Os seus desenhos " + String.join(", ", designs) + " são trocados pelos do arquivo.");
        if (!b.left.isEmpty()) m.append(" Ficam de fora, porque não há lugar para eles aqui: ").append(String.join(", ", b.left)).append('.');
        if (b.revision > Pnc.REVISION) m.append(" Feito por uma versão mais nova: o que esta não usa fica guardado e sai de novo ao exportar.");
        Ui.confirmDanger(this, title, m.toString(), yes, () -> keep(b));
    }

    /** The answer was yes: the skins installed, then the prefs written in one go */
    private void keep(Pnc.Bundle b) {
        ControlsDoc all = TouchColors.layout(this);
        new Thread(() -> {
            String w = keep(this, b, all, null);
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                if (w != null) { failed("O arquivo não foi importado", "Não foi possível guardar neste aparelho (" + w + ")."); return; }
                getIntent().putExtra("import_toast", b.layout == null ? "Visual importado e em uso" : "Layout importado");
                recreate();
            });
        }, "controls-import").start();
    }

    /**
     * A checked bundle kept: its skins installed, then the touch_controls prefs written in one go. all: the layout for all games as drawn now (null for a
     * bundle without one). kitGame: null for the player's own import; a build kit's game (its title ID) keeps every skin and pref the player has
     * (Pnc.kitEdits), naming them in the bundle's left. Off the page's thread. Returns null, or why it was not kept (nothing changed then).
     */
    static String keep(android.content.Context c, Pnc.Bundle b, ControlsDoc all, String kitGame) {
        File root = Skins.root(c);
        synchronized (Skins.class) {   // one skin unpacked at a time: the page's import and a kit's share the skins' .installing
            SharedPreferences p = Prefs.open(c, "touch_controls");
            Map<String, ?> now = new LinkedHashMap<>(p.getAll());
            Map<String, String> folders = new LinkedHashMap<>();
            try {
                room(root, b);
                for (Map.Entry<String, Map<String, byte[]>> s : b.skins.entrySet()) {
                    SkinZip.Skin k = skin(root, s.getKey(), s.getValue());
                    if (kitGame != null && SkinZip.installed(root, k.folder)) {   // a skin of that name is on the device: the game uses it, it is not replaced
                        SkinZip.discard(root);
                        b.left.add("o visual dele " + k.name + " (há um com esse nome neste aparelho)");
                    } else SkinZip.commit(root, k);
                    folders.put(s.getKey(), k.folder);
                }
                Map<String, Object> edits = Pnc.edits(b, now, all, folders);
                if (kitGame != null) {
                    java.util.Set<String> kept = new java.util.TreeSet<>();
                    edits = Pnc.kitEdits(edits, now, kitGame, kept);
                    if (!kept.isEmpty()) b.left.add("o seu " + String.join(", ", kept));
                } else {   // the player's own import of a game's layout: the game draws it, also over a kit layout chosen before
                    for (String g : b.games.keySet()) {
                        String choice = dev.peanuts.touch.KitLayouts.choiceKey(g);
                        if (choice != null) edits.put(choice, dev.peanuts.touch.KitLayouts.OWN);
                    }
                }
                if (b.backdrop != null && !EditorBackdrop.own(c, b.backdrop) && EditorBackdrop.OWN.equals(edits.get(EditorBackdrop.PREF)))
                    edits.put(EditorBackdrop.PREF, EditorBackdrop.GAME);   // its picture did not decode: the last game played instead
                SharedPreferences.Editor e = p.edit();
                for (Map.Entry<String, Object> x : edits.entrySet()) {
                    Object v = x.getValue();
                    if (v == null) e.remove(x.getKey());
                    else if (v instanceof Float) e.putFloat(x.getKey(), (Float) v);
                    else if (v instanceof Integer) e.putInt(x.getKey(), (Integer) v);
                    else if (v instanceof Boolean) e.putBoolean(x.getKey(), (Boolean) v);
                    else e.putString(x.getKey(), String.valueOf(v));
                }
                e.commit();
                return null;
            } catch (IllegalArgumentException | IOException e) {
                android.util.Log.w("nxnative", "on-screen controls: import not kept: " + e);
                SkinZip.discard(root);
                return e.getMessage() != null ? e.getMessage() : String.valueOf(e);
            }
        }
    }

    /** The most a build kit's controller file may be: one game's layouts and a skin or two */
    private static final long KIT_MAX = 16L << 20;

    /**
     * A build kit's controller layouts (every ux/*.pnc, by file name), kept for its game only (Pnc.forGame) as the game's kit layouts (KitLayouts), which the
     * game's page lets the player switch to; they replace the kit's layouts before and never the player's own. The skins and settings the files have for the
     * game are kept as before, never over the player's (Pnc.kitEdits). kitName: for "from the … kit". Off the main thread. Returns what happened, for the
     * log and the kit's note: null when the kit has no controller layout.
     */
    public static String keepKitControls(android.content.Context c, File kitDir, String titleId, String kitName) {
        String id = titleId == null ? "" : titleId.toUpperCase(java.util.Locale.ROOT);
        if (GameLayouts.key(id) == null) return "o layout dele não diz de que jogo é";
        File[] files = new File(kitDir, "ux").listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".pnc"));
        if (files == null || files.length == 0) { dropKitControls(c, id); return null; }   // an update without them: the kit's layouts before go
        java.util.Arrays.sort(files);
        List<String> notes = new ArrayList<>();
        List<Pnc.Bundle> games = new ArrayList<>();
        for (File f : files) {
            try {   // an untrusted file: whatever it does, the other files and the install go on
                if (f.length() > KIT_MAX) throw new IllegalArgumentException("maior que " + (KIT_MAX >> 20) + " MB");
                List<Pnc.Input> in = new ArrayList<>();
                in.add(new Pnc.Input(f.getName(), java.nio.file.Files.readAllBytes(f.toPath())));
                Pnc.Bundle read = Pnc.read(in, "", 0f, 0f);
                if (read.screensOnly) { notes.add(f.getName() + " é um layout convertido, não um arquivo .pnc"); continue; }
                games.add(Pnc.forGame(read, id));
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("nxnative", "on-screen controls: kit layout " + f.getName() + " not read: " + e);
                notes.add(f.getName() + " não pôde ser lido (" + (e.getMessage() != null ? e.getMessage() : String.valueOf(e)) + ")");
            }
        }
        List<ControlsDoc> layouts = KitLayouts.collect(games, id);   // taken out of the bundles: what stays is their settings and skins
        Pnc.Bundle rest = new Pnc.Bundle();
        for (Pnc.Bundle g : games) {
            for (Map.Entry<String, Map<String, Object>> s : g.gameSettings.entrySet())
                for (Map.Entry<String, Object> x : s.getValue().entrySet()) rest.gameSettings.computeIfAbsent(s.getKey(), k -> new java.util.TreeMap<>()).putIfAbsent(x.getKey(), x.getValue());   // the first file's wins
            for (Map.Entry<String, Map<String, byte[]>> k : g.skins.entrySet()) rest.skins.putIfAbsent(k.getKey(), k.getValue());
            rest.left.addAll(g.left);
        }
        if (!rest.gameSettings.isEmpty() || !rest.skins.isEmpty()) {
            String why = keep(c, rest, null, id);   // no layout for all games in it: all is not read
            if (why != null) notes.add("os ajustes do controle dele não foram guardados: " + why);
        }
        synchronized (Skins.class) {   // as keep: one writer of the controller prefs at a time
            SharedPreferences p = Prefs.open(c, "touch_controls");
            SharedPreferences.Editor e = p.edit();
            for (Map.Entry<String, Object> x : KitLayouts.install(p.getAll(), id, kitName, layouts).entrySet())
                if (x.getValue() == null) e.remove(x.getKey()); else e.putString(x.getKey(), (String) x.getValue());
            e.commit();
        }
        String done = layouts.isEmpty() ? "nenhum layout de controle para este jogo" : layouts.size() == 1 ? "1 layout de controle para este jogo" : layouts.size() + " layouts de controle para este jogo";
        if (!rest.left.isEmpty()) notes.add("ficaram como estão: " + String.join(", ", rest.left));
        return notes.isEmpty() ? done : done + "; " + String.join("; ", notes);
    }

    /** A build kit removed (PnkStore.remove): its layouts go, and a game that drew one draws its own layout, else the layout for all games */
    public static void dropKitControls(android.content.Context c, String titleId) {
        String id = titleId == null ? "" : titleId.toUpperCase(java.util.Locale.ROOT);
        if (KitLayouts.key(id) == null) return;
        synchronized (Skins.class) {
            SharedPreferences p = Prefs.open(c, "touch_controls");
            SharedPreferences.Editor e = p.edit();
            for (String k : KitLayouts.remove(p.getAll(), id).keySet()) e.remove(k);
            e.commit();
        }
    }

    /** A picked file's bytes, null when it is larger than Pnc.MAX_FILE */
    private byte[] bytes(Uri u) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(u)) {
            if (in == null) throw new IOException("no stream");
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            for (int k; (k = in.read(b)) > 0; ) {
                buf.write(b, 0, k);
                if (buf.size() > Pnc.MAX_FILE) return null;
            }
            return buf.toByteArray();
        }
    }

    /** The skins of a bundle fit on the device: twice their size (unpacked to check, then kept) and 64 MB to spare; else IllegalArgumentException */
    private static void room(File root, Pnc.Bundle b) {
        long need = 2 * Pnc.skinBytes(b) + (64L << 20), free = (root.isDirectory() ? root : root.getParentFile()).getUsableSpace();
        if (Pnc.skinBytes(b) > 0 && free < need) throw new IllegalArgumentException("Falta espaço livre para os visuais dele (" + (need >> 20) + " MB necessários).");
    }

    /** A picked file's name ("" when the picker gives none) */
    private String fileName(Uri u) {
        try (android.database.Cursor c = getContentResolver().query(u, new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (RuntimeException e) {
            android.util.Log.w("nxnative", "on-screen controls: no name for the picked file: " + e);
        }
        return "";
    }

    private void failed(String title, String what) { new dev.peanuts.ui.Sheet(this).setTitle(title).setMessage(what).setPositiveButton("OK", null).show(); }

    /** Spacing and offset, for landscape and portrait apart: four sliders of -20 to 20 % of the screen each, kept at once */
    private void spacing() {
        int max = ControllerSettings.SHIFT_MAX;
        String[] steps = new String[2 * max + 1];
        for (int i = -max; i <= max; i++) steps[i + max] = (i > 0 ? "+" : "") + i + " %";
        dev.peanuts.ui.Sheet.Body box = new dev.peanuts.ui.Sheet.Body(this), sliders = new dev.peanuts.ui.Sheet.Body(this);
        boolean[] land = {true};
        Runnable fill = () -> {
            sliders.removeAllViews();
            for (int k = 0; k < ControllerSettings.SHIFTS.length; k++) {
                String key = ControllerSettings.shiftKey(ControllerSettings.SHIFTS[k], land[0]);
                sliders.group(dev.peanuts.ui.Sheet.slider(this, SHIFT_WORDS[k][0], steps, Math.round(prefs().getFloat(key, 0) * 100) + max,
                        SHIFT_WORDS[k][1], SHIFT_WORDS[k][2], i -> { prefs().edit().putFloat(key, (i - max) / 100f).commit(); preview.reload(); }));
            }
        };
        box.group(dev.peanuts.ui.Sheet.tabs(this, new String[] {"Deitada", "Em pé"}, 0, i -> { land[0] = i == 0; fill.run(); }));
        box.group(sliders);
        fill.run();
        PUi.sheet(this, "Espaço e deslocamento", box).setPositiveButton("Pronto", null).show();
    }
}
