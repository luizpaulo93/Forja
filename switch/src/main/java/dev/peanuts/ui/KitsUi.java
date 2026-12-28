package dev.peanuts.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.app.R;
import dev.peanuts.build.BuildLogBundle;
import dev.peanuts.build.KitNotes;
import dev.peanuts.build.Kits;
import dev.peanuts.build.KitsAhead;
import dev.peanuts.build.ModKits;
import dev.peanuts.build.PnkFeedClient;
import dev.peanuts.build.PnkMigration;
import dev.peanuts.build.PnkStore;
import dev.peanuts.build.PnkTrust;

/**
 * Settings › App › Updates › Build kits (peanuts-docs/development/BUILD-KITS.md): remote .pnk kit feed controls, trust status,
 * legacy migration, local .pnk import, and (on APKs with legacy remote kits) KitsAhead controls.
 */
final class KitsUi {
    private KitsUi() {}

    private static final Object CACHE_LOCK = new Object();
    private static volatile Map<String, PnkFeedClient.FeedEntry> cachedEntries = Collections.emptyMap();
    private static volatile Map<String, Long> cachedAt = Collections.emptyMap();
    private static final Map<String, List<Consumer<PnkFeedClient.FeedEntry>>> inFlightEntries = new HashMap<>();
    private static volatile PnkFeedClient.FeedSnapshot cachedSnapshot, lastFetched;   // lastFetched stays when a kit changes: only its time is read
    private static volatile java.util.Set<String> cachedMine = java.util.Collections.emptySet();   // the library's title IDs, also of games the scan did not see
    private static final long ENTRY_CACHE_TTL_MS = 15_000L;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final List<WeakReference<HomeBar.Item>> syncButtons = new ArrayList<>();
    private static final WeakHashMap<HomeBar.Item, ObjectAnimator> syncSpinners = new WeakHashMap<>();
    private static final AtomicBoolean manualSyncing = new AtomicBoolean();
    private static boolean promptShownThisProcess;
    private static boolean promptActive;

    /** Whether the first-start kit feed prompt is currently on screen. */
    static boolean asking() { return promptActive; }

    /** The setup's last question, for an app that was set up before the setup asked it (shown at most once per process, never stacked over LayoutChoice or SmallerApp). */
    static void offerFeedOnFirstStart(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        if (!PeanutsPrefs.setupDone(a)) return;
        if (promptShownThisProcess || promptActive || LayoutChoice.asking() || SmallerApp.asking()) return;
        if (!PnkFeedClient.feedPromptNeeded(a)) return;
        promptShownThisProcess = true;
        promptActive = true;
        new Sheet(a)
                .setTitle("Manter os jogos de Switch atualizados?")
                .setMessage("Jogos novos e correções chegam em kits pequenos, sem atualizar o app: uma vez por dia, quando houver internet. Todo kit é assinado e conferido antes do uso.")
                .setPositiveButton("Procurar kits novos", (d, w) -> {
                    KitsAhead.allow(a, true);
                    updateSyncButtons();
                    syncPnkFeed(a, null);
                })
                .setNegativeButton("Agora não", (d, w) -> {
                    PnkFeedClient.markFeedPromptSeen(a);
                    updateSyncButtons();
                })
                .setOnCancelListener(d -> {
                    PnkFeedClient.markFeedPromptSeen(a);
                    updateSyncButtons();
                })
                .setOnDismissListener(d -> promptActive = false)
                .show();
    }

    /** Updates visibility of every live Home top-right Sync button based on whether automatic feed sync is off. */
    static void updateSyncButtons() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            UI.post(KitsUi::updateSyncButtons);
            return;
        }
        synchronized (syncButtons) {
            Iterator<WeakReference<HomeBar.Item>> it = syncButtons.iterator();
            while (it.hasNext()) {
                HomeBar.Item b = it.next().get();
                if (b == null || isActivityGone(b.getContext())) {
                    it.remove();
                    continue;
                }
                b.setVisibility(View.GONE);   // Forja: os kits vêm no app; os mais novos ficam em Settings › App › Build kits
            }
        }
    }

    private static boolean isActivityGone(Context c) {
        if (!(c instanceof Activity)) return false;
        Activity a = (Activity) c;
        return a.isFinishing() || a.isDestroyed();
    }

    private static void stopSyncSpinner(HomeBar.Item b, ImageView icon) {
        if (b != null) {
            ObjectAnimator spin = syncSpinners.remove(b);
            if (spin != null) spin.cancel();
            b.setEnabled(true);
        }
        if (icon != null) icon.setRotation(0f);
    }

    /** Home bar button (visible only while automatic feed sync is off): runs an explicit HTTPS kit catalog sync. */
    static View syncButton(Activity a) {
        HomeBar.Item b = HomeBar.item(a, R.drawable.ic_build, "Buscar kits de jogos", "Buscar kits de jogos", null, null);
        Drawable d = Icons.get(a, "sync", Icons.Ink.NORMAL);
        ImageView icon = (ImageView) b.getChildAt(0);
        if (d != null) icon.setImageDrawable(d);
        android.content.res.Configuration cf = a.getResources().getConfiguration();
        b.word.setVisibility(HomeViews.dock(cf.screenWidthDp, cf.screenHeightDp, cf.smallestScreenWidthDp) ? View.GONE : View.VISIBLE);
        b.word.setText("Procurar");
        b.setVisibility(View.GONE);
        b.setEnabled(!manualSyncing.get());
        synchronized (syncButtons) {
            syncButtons.add(new WeakReference<>(b));
        }
        b.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.setVisibility(View.GONE);
                v.setEnabled(!manualSyncing.get());
            }
            @Override public void onViewDetachedFromWindow(View v) {
                stopSyncSpinner(b, icon);
            }
        });
        b.setOnClickListener(Haptics.on(Haptics.Word.CLICK, v -> startManualSync(a, b, icon)));
        return b;
    }

    private static void startManualSync(Activity a, HomeBar.Item b, ImageView icon) {
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        if (!manualSyncing.compareAndSet(false, true)) return;
        stopSyncSpinner(b, icon);
        b.setEnabled(false);
        ObjectAnimator spin = ObjectAnimator.ofFloat(icon, "rotation", 0f, 360f);
        spin.setDuration(800L);
        spin.setRepeatCount(ValueAnimator.INFINITE);
        spin.setInterpolator(new LinearInterpolator());
        syncSpinners.put(b, spin);
        spin.start();
        Context app = a.getApplicationContext();
        WeakReference<Activity> aRef = new WeakReference<>(a);
        WeakReference<HomeBar.Item> bRef = new WeakReference<>(b);
        WeakReference<ImageView> iconRef = new WeakReference<>(icon);
        new Thread(() -> {
            PnkFeedClient.FeedSnapshot res = null;
            try {
                res = PnkFeedClient.syncFeedManual(app, null);
            } catch (RuntimeException e) {
                res = new PnkFeedClient.FeedSnapshot(false, "", "", 0L, 0L, Collections.emptyList(),
                        e.getMessage() != null ? e.getMessage() : "Não foi possível procurar kits novos.");
            } finally {
                PnkFeedClient.FeedSnapshot snap = res;
                UI.post(() -> {
                    manualSyncing.set(false);
                    stopSyncSpinner(bRef.get(), iconRef.get());
                    synchronized (syncButtons) {
                        Iterator<WeakReference<HomeBar.Item>> it = syncButtons.iterator();
                        while (it.hasNext()) {
                            HomeBar.Item item = it.next().get();
                            if (item == null || isActivityGone(item.getContext())) {
                                it.remove();
                            } else {
                                item.setEnabled(true);
                            }
                        }
                    }
                    if (snap != null && snap.signatureVerified && snap.error == null) {
                        cacheSnapshot(snap);
                        Library.kitsChanged();
                    }
                    Activity act = aRef.get();
                    if (act == null || act.isFinishing() || act.isDestroyed()) return;
                    if (snap != null && snap.signatureVerified && snap.error == null) {
                        int total = snap.entries.size();
                        int ready = 0;
                        int newerApp = 0;
                        for (PnkFeedClient.FeedEntry e : snap.entries) {
                            if (!e.compatible) {
                                newerApp++;
                            } else if (e.hasUpdate || (e.impact == PnkFeedClient.UpdateImpact.FRESH_INSTALL && pnkCanDownload(e))) {
                                ready++;
                            }
                        }
                        StringBuilder msg = new StringBuilder();
                        msg.append(total == 1 ? "1 kit conferido." : total + " kits conferidos.");
                        if (ready > 0) {
                            msg.append(" ").append(ready).append(ready == 1 ? " kit está pronto para instalar ou atualizar." : " kits estão prontos para instalar ou atualizar.");
                        } else {
                            msg.append(" Tudo em dia.");
                        }
                        if (newerApp > 0) {
                            msg.append(" ").append(newerApp).append(newerApp == 1 ? " precisa de um app mais novo." : " precisam de um app mais novo.");
                        }
                        new Sheet(act)
                                .setTitle("Lista de kits atualizada")
                                .setMessage(msg.toString())
                                .setPositiveButton("OK", null)
                                .setNegativeButton("Ligar a busca automática", (d, w) -> {
                                    KitsAhead.allow(act, true);
                                    updateSyncButtons();
                                    Library.kitsChanged();
                                })
                                .show();
                    } else {
                        String err = (snap != null && snap.error != null) ? snap.error : "Não foi possível procurar kits novos.";
                        new Sheet(act)
                                .setTitle("A busca de kits falhou")
                                .setMessage(err)
                                .setPositiveButton("OK", null)
                                .show();
                    }
                });
            }
        }, "pnk-manual-sync").start();
    }

    static View row(Activity a) {
        PUi.Setting r = new PUi.Setting(a, "", "Kits de montagem", null).chevron(a);
        r.value(cachedRowLine(a));
        r.view.setMinimumHeight(PUi.dp(a, 48));
        r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> KitsPage.open(a, false)));
        refreshSummaryAsync(a, () -> {
            if (r.view.isAttachedToWindow()) r.value(cachedRowLine(a));
        });
        return r.view;
    }

    /** In-memory row text (zero disk I/O or JSON parsing on the UI thread). */
    private static String cachedRowLine(Activity a) {
        PnkFeedClient.FeedSnapshot snap = cachedSnapshot;
        int updates = 0, signed = 0;
        if (snap != null) for (PnkFeedClient.FeedEntry e : snap.entries)
            if (e.hasUpdate && (GameSheet.titleOf(e.titleId) != null || cachedMine.contains(e.titleId))) { if (e.fromFile) signed++; else updates++; }
        String s = updates == 0 ? "" : updates == 1 ? "1 atualização" : updates + " atualizações";
        if (signed > 0) s += (s.isEmpty() ? "" : ", e ") + (signed == 1 ? "um kit assinado para um arquivo seu" : signed + " kits assinados para arquivos seus");
        if (!s.isEmpty()) return s;
        return PnkFeedClient.feedAllowed(a) ? "O que monta os seus jogos, em dia" : "O que monta os seus jogos. Não procura novos";
    }

    // ---- In-memory .pnk feed cache (zero UI-thread disk/JSON I/O) ----

    static PnkFeedClient.FeedEntry cachedEntry(String titleId) {
        if (titleId == null || titleId.isEmpty()) return null;
        return cachedEntries.get(titleId.toUpperCase(Locale.ROOT));
    }

    static void cacheFeedEntry(String titleId, PnkFeedClient.FeedEntry entry) {
        if (titleId == null || titleId.isEmpty()) return;
        String key = titleId.toUpperCase(Locale.ROOT);
        synchronized (CACHE_LOCK) {
            Map<String, PnkFeedClient.FeedEntry> nextEntries = new HashMap<>(cachedEntries);
            Map<String, Long> nextAt = new HashMap<>(cachedAt);
            if (entry == null) {
                nextEntries.remove(key);
            } else {
                nextEntries.put(key, entry);
            }
            nextAt.put(key, System.currentTimeMillis());
            cachedEntries = Collections.unmodifiableMap(nextEntries);
            cachedAt = Collections.unmodifiableMap(nextAt);
        }
    }

    static void cacheSnapshot(PnkFeedClient.FeedSnapshot snap) {
        if (snap == null) return;
        long now = System.currentTimeMillis();
        Map<String, PnkFeedClient.FeedEntry> nextEntries = new HashMap<>();
        Map<String, Long> nextAt = new HashMap<>();
        for (PnkFeedClient.FeedEntry e : snap.entries) {
            if (e.titleId == null || e.titleId.isEmpty() || "fixes".equalsIgnoreCase(e.titleId)) continue;
            String key = e.titleId.toUpperCase(Locale.ROOT);
            nextEntries.put(key, e);
            nextAt.put(key, now);
        }
        synchronized (CACHE_LOCK) {
            cachedSnapshot = snap;
            lastFetched = snap;
            cachedEntries = Collections.unmodifiableMap(nextEntries);
            cachedAt = Collections.unmodifiableMap(nextAt);
        }
    }

    static void invalidateFeedCache() {
        synchronized (CACHE_LOCK) {
            cachedEntries = Collections.emptyMap();
            cachedAt = Collections.emptyMap();
            cachedSnapshot = null;
        }
    }

    private static void refreshSummaryAsync(Activity a, Runnable onDone) {
        Context app = a.getApplicationContext();
        new Thread(() -> {
            PnkFeedClient.FeedSnapshot snap = PnkFeedClient.readCachedSnapshot(app);
            cacheSnapshot(snap);
            java.util.Set<String> mine = new java.util.HashSet<>();
            for (LibraryScanner.Title t : KitShelf.library(app)) mine.add(t.titleId.toUpperCase(Locale.ROOT));
            cachedMine = mine;
            if (onDone != null) {
                a.runOnUiThread(() -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    onDone.run();
                });
            }
        }, "pnk-ui-summary").start();
    }

    /** Coalesces concurrent refreshes for the same titleId off the UI thread and delivers back on the UI thread. */
    static void refreshFeedEntryAsync(Activity a, String titleId, Consumer<PnkFeedClient.FeedEntry> onReady) {
        if (a == null || titleId == null || titleId.isEmpty()) return;
        String key = titleId.toUpperCase(Locale.ROOT);
        Long at;
        PnkFeedClient.FeedEntry existing;
        boolean startWorker = false;
        synchronized (CACHE_LOCK) {
            at = cachedAt.get(key);
            existing = cachedEntries.get(key);
            if (at == null || (System.currentTimeMillis() - at) >= ENTRY_CACHE_TTL_MS) {
                List<Consumer<PnkFeedClient.FeedEntry>> waiters = inFlightEntries.get(key);
                if (waiters == null) {
                    waiters = new ArrayList<>();
                    inFlightEntries.put(key, waiters);
                    startWorker = true;
                }
                if (onReady != null) waiters.add(onReady);
            }
        }
        if (at != null && (System.currentTimeMillis() - at) < ENTRY_CACHE_TTL_MS) {
            if (onReady != null) onReady.accept(existing);
            return;
        }
        if (!startWorker) return;
        Context app = a.getApplicationContext();
        new Thread(() -> {
            PnkFeedClient.FeedEntry entry = PnkFeedClient.entryFor(app, key);
            List<Consumer<PnkFeedClient.FeedEntry>> waiters;
            synchronized (CACHE_LOCK) {
                cacheFeedEntry(key, entry);
                waiters = inFlightEntries.remove(key);
            }
            if (waiters != null && !waiters.isEmpty()) {
                a.runOnUiThread(() -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    for (Consumer<PnkFeedClient.FeedEntry> w : waiters) w.accept(entry);
                });
            }
        }, "pnk-entry").start();
    }

    private static void safeDismiss(Activity a, android.app.AlertDialog d) {
        if (d == null || a.isFinishing() || a.isDestroyed()) return;
        try {
            if (d.isShowing()) d.dismiss();
        } catch (IllegalArgumentException ignored) {
        }
    }

    static boolean pnkHasUpdateNotice(PnkFeedClient.FeedEntry e) {
        return e != null && (e.hasUpdate || !e.compatible || e.impact == PnkFeedClient.UpdateImpact.NEEDS_NEWER_APP);
    }

    static boolean pnkHasLibraryNotice(PnkFeedClient.FeedEntry e) {
        return e != null && (pnkHasUpdateNotice(e)
                || (e.impact == PnkFeedClient.UpdateImpact.FRESH_INSTALL && pnkCanDownload(e)));
    }

    static boolean pnkCanDownload(PnkFeedClient.FeedEntry e) {
        return e != null
                && e.compatible
                && e.impact != PnkFeedClient.UpdateImpact.NEEDS_NEWER_APP
                && (e.hasUpdate || e.impact == PnkFeedClient.UpdateImpact.FRESH_INSTALL)
                && e.downloadUrl != null
                && !e.downloadUrl.isEmpty();
    }

    static boolean pnkIsPlayOnly(PnkFeedClient.FeedEntry e) {
        return e != null && (e.impact == PnkFeedClient.UpdateImpact.PLAY_ONLY
                || e.impact == PnkFeedClient.UpdateImpact.META_ONLY);
    }

    static String pnkImpactBadge(PnkFeedClient.FeedEntry e) {
        if (e == null) return null;
        if (!e.compatible || e.impact == PnkFeedClient.UpdateImpact.NEEDS_NEWER_APP) {
            String app = appFor(e);
            return app == null ? "Precisa de um app mais novo" : "Precisa do app " + app;
        }
        if (e.fromFile && e.hasUpdate) return "O kit assinado chegou";
        switch (e.impact) {
            case PLAY_ONLY:
            case META_ONLY:
                return "Atualização pronta, sem montar de novo";
            case UPDATE:
                return "Atualização disponível";
            case REBUILD_CONTENT:
            case REBUILD_SHADERS:
            case REBUILD_CODE:
                return "Atualização disponível, monte de novo";
            case FRESH_INSTALL:
                return "Kit disponível";
            default:
                return null;
        }
    }

    static String pnkImpactDetail(PnkFeedClient.FeedEntry e) {
        if (e == null) return "Nenhuma atualização de kit encontrada.";
        String ver = (e.version == null || e.version.isEmpty()) ? "Versão nova" : "Versão " + e.version;
        if (!e.compatible || e.impact == PnkFeedClient.UpdateImpact.NEEDS_NEWER_APP) {
            String app = appFor(e);
            return app == null ? "Precisa de um app mais novo." : "Precisa do app versão " + app + " ou mais novo.";
        }
        if (e.fromFile && e.hasUpdate) return "Você usa um kit que veio de arquivo. O assinado chegou.";
        switch (e.impact) {
            case PLAY_ONLY:
                return ver + " está pronto. Não é preciso montar de novo.";
            case META_ONLY:
                return ver + " só atualiza informações. Não é preciso montar de novo.";
            case UPDATE:
                return ver + " está disponível. Depois do download o app diz se é preciso montar de novo.";
            case REBUILD_SHADERS:
                return ver + " está disponível. É preciso refazer os shaders.";
            case REBUILD_CODE:
                return ver + " está disponível. É preciso refazer o código do jogo.";
            case REBUILD_CONTENT:
                return ver + " está disponível. É preciso montar de novo.";
            case FRESH_INSTALL:
                return ver + " está disponível para instalar.";
            default:
                return "Em dia.";
        }
    }

    /** The release the waiting version needs, or null when the feed does not say */
    private static String appFor(PnkFeedClient.FeedEntry e) {
        PnkFeedClient.KitVersion w = e.waiting();
        return w == null || w.minAppVersion == null || w.minAppVersion.isEmpty() ? null : w.minAppVersion;
    }

    /** Takes the newest signed kit this app can use, with its progress in a dialog; afterInstalled runs once it is in place */
    static void downloadPnkUpdate(Activity a, PnkFeedClient.FeedEntry entry, Runnable afterInstalled) {
        if (a == null || entry == null) return;
        PnkFeedClient.KitVersion v = entry.newest();
        if (!entry.compatible || v == null) {
            new Sheet(a).setTitle("Precisa de um app mais novo")
                    .setMessage(pnkImpactDetail(entry))
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        if (!pnkCanDownload(entry)) return;
        if (entry.fromFile) {   // the player's own file is in use: it never goes without a question
            KitShelf.Item i = new KitShelf.Item(false, entry.titleId, entry.name, true);
            i.entry = entry;
            i.have = entry.installedVersion;
            i.next = v.version;
            i.state = KitShelf.State.SIGNED;
            KitAsk.signed(a, i, afterInstalled);
            return;
        }
        KitShelf.Item i = new KitShelf.Item(false, entry.titleId, entry.name, true);
        KitAsk.get(a, i, entry.installed ? null : v.says(null, KitPhone.of(a, entry.titleId)), v.version, () -> fetch(a, entry, v, afterInstalled));
    }

    private static void fetch(Activity a, PnkFeedClient.FeedEntry entry, PnkFeedClient.KitVersion v, Runnable afterInstalled) {
        String key = "k:" + entry.titleId;
        Sheet.Body box = new Sheet.Body(a);
        box.group(PUi.small(a, entry.name + ", kit de montagem " + v.version));
        TextView line = box.text("");
        android.widget.ProgressBar bar = Strip.card(a);
        bar.setMax(1000);
        box.add(bar, 10);
        android.app.AlertDialog d = new Sheet(a).icon("kit").setTitle("Pegando o kit").setView(box)
                .setNegativeButton("Cancelar", (x, w) -> { KitWork.Step s = KitWork.of(key); if (s != null) s.stop = true; }).show();
        d.setCanceledOnTouchOutside(false);
        Runnable tick = () -> {
            KitWork.Step s = KitWork.of(key);
            if (s == null) { safeDismiss(a, d); return; }   // another place had asked for the same kit, and it is in place
            if (!s.runs()) return;
            line.setText(s.waiting ? "O próximo da fila" : s.checking ? "Conferindo a assinatura" : "Downloading, " + BuildLogBundle.size(s.done) + " de " + BuildLogBundle.size(Math.max(s.total, v.sizeBytes)));
            bar.setProgress(s.permille());
        };
        KitWork.listen(tick);
        d.setOnDismissListener(x -> KitWork.unlisten(tick));
        KitWork.kit(a, entry.titleId, v, e -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            safeDismiss(a, d);
            if (e instanceof KitWork.Stopped) return;
            if (e != null) {
                Feel.refused(a);
                new Sheet(a).setTitle("O download do kit falhou").setMessage(KitWork.words(e)).setPositiveButton("OK", null).show();
                return;
            }
            Feel.accepted(a);
            Library.rescan(a, () -> { if (!a.isFinishing() && !a.isDestroyed() && afterInstalled != null) afterInstalled.run(); });
        });
        tick.run();
    }

    /** A game's kit was installed, removed or changed: what was read of the feed is read again, and Home with it */
    static void kitChanged() {
        invalidateFeedCache();
        Library.kitsChanged();
    }

    /** When the feed was fetched last, 0 for never */
    static long fetchedAt() { PnkFeedClient.FeedSnapshot s = lastFetched; return s == null ? 0 : s.fetchedAtMs; }

    /**
     * The game sheet's row (GameSheet): which build kit the game builds with and, when its pack was built with an older one, that a newer one is there;
     * a tap shows What's new. null in a bundled APK and for a game with no kit
     */
    static View sheetRow(Activity a, String titleId, String name, java.io.File pack) {
        if (!Kits.remote()) return null;
        String now = Kits.version(a, titleId);
        String mark = Kits.mark(a, titleId, pack);
        if (mark != null) {   // an unsigned kit: no release names it, so no version and no What's new
            PUi.Setting r = new PUi.Setting(a, "", "Kit de montagem", null).value(mark.equals(Kits.MARK)
                    ? "Kit sem assinatura, não conferido" : "Montado com um kit sem assinatura. Monte de novo com o assinado");
            Icons.tile((TextView) r.view.getChildAt(0), "kit");
            return r.view;
        }
        if (now.isEmpty()) return null;
        String built = Kits.keptVersion(pack);
        java.util.List<KitNotes.Version> h = Kits.history(a, titleId);
        String date = h.isEmpty() || !h.get(0).version.equals(now) ? null : day(h.get(0).date);
        String value = !built.isEmpty() && KitNotes.compare(built, now) < 0 ? "Montado com " + built + ". Versão " + now + " está pronto, monte de novo para usar."
                : Kits.isUnchecked(a, titleId) ? "Não conferido, um arquivo seu" : now + (date == null ? "" : ", " + date) + (h.isEmpty() ? "" : ". O que há de novo");
        PUi.Setting r = new PUi.Setting(a, "", "Kit de montagem", null).value(value);
        if (!h.isEmpty()) { r.chevron(a); r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> history(a, titleId, name, built))); }
        Icons.tile((TextView) r.view.getChildAt(0), "kit");
        return r.view;
    }

    /** What's new in the build kit: the game's versions, newest first, the one its pack was built with marked in use. Three show, the older ones on a tap */
    static void history(Activity a, String titleId, String name, String inUse) {
        java.util.List<KitNotes.Version> h = Kits.history(a, titleId);
        String now = Kits.version(a, titleId);
        Sheet.Body wrap = new Sheet.Body(a);
        wrap.text(name);
        Sheet.Body older = new Sheet.Body(a);
        int n = 0;
        for (KitNotes.Version v : h) {
            String d = day(v.date);
            View e = version(a, v.version + (v.version.equals(inUse) ? ", em uso" : v.version.equals(now) && !inUse.isEmpty() && KitNotes.compare(inUse, now) < 0 ? ", pronto" : ""),
                    (d == null ? "" : d + ", ") + "desde " + v.app, v.notes, false);
            (n++ < SHOWN ? wrap : older).group(e);
        }
        if (n > SHOWN) {
            android.widget.Button more = PUi.button(a, n == SHOWN + 1 ? "Mostrar a versão antiga" : "Mostrar " + (n - SHOWN) + " versões antigas", PUi.Kind.QUIET, null);
            more.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> {
                more.setVisibility(View.GONE);
                older.setVisibility(View.VISIBLE);
                older.requestFocus();   // a controller goes on reading where the button was
            }));
            more.setLayoutParams(PUi.wrap());
            wrap.add(more, Sheet.NOTE);   // a quiet line of the list above
            older.setVisibility(View.GONE);
            older.setFocusable(true);
            wrap.group(older);
        }
        if (h.isEmpty()) wrap.text("Ainda não há histórico do kit deste jogo.");
        PUi.sheet(a, "O que há de novo no kit", wrap).setPositiveButton("Fechar", null).show();
    }

    private static final int SHOWN = 3;

    /**
     * A version as What's new shows it, of a build kit or a mod kit: its number and the line below it (null: without), where it comes from, then each kind's heading
     * with its sentences, and who made it, once below the sentences of the same people
     */
    static LinearLayout version(Activity a, String title, String below, java.util.List<KitNotes.Note> notes, boolean mod) {
        LinearLayout e = new LinearLayout(a);
        e.setOrientation(LinearLayout.VERTICAL);
        e.setBackground(PUi.round(PUi.col(a, dev.peanuts.app.R.color.pn_tint), PUi.dp(a, 16), 0, 0));
        e.setPadding(PUi.dp(a, 16), PUi.dp(a, 12), PUi.dp(a, 16), PUi.dp(a, 12));
        if (title != null) e.addView(PUi.text(a, title, 15, dev.peanuts.app.R.color.pn_text, 700), PUi.wrap());
        if (below != null) e.addView(PUi.small(a, below), PUi.wrap());
        java.util.List<KitNotes.Note> told = new java.util.ArrayList<>();
        for (KitNotes.Note n : notes) if (n.kind.equals(KitNotes.ABOUT)) PUi.add(e, PUi.text(a, n.text, 15, dev.peanuts.app.R.color.pn_text_2, 400), 3); else told.add(n);
        String kind = "";
        for (int i = 0; i < told.size(); i++) {
            KitNotes.Note n = told.get(i);
            String head = heading(n.kind, mod);
            if (!n.kind.equals(kind) && !head.isEmpty()) PUi.add(e, PUi.text(a, head, 13, dev.peanuts.app.R.color.pn_accent, 700), 8);
            kind = n.kind;
            PUi.add(e, PUi.body(a, n.text), head.isEmpty() ? 8 : 3);
            String by = KitNotes.by(n.authors);
            if (!by.isEmpty() && (i + 1 == told.size() || !told.get(i + 1).authors.equals(n.authors))) PUi.add(e, PUi.small(a, by), 3);
        }
        return e;
    }

    /** A kind's heading; "" for a kind this app does not know: its sentences stand without one */
    private static String heading(String kind, boolean mod) {
        switch (kind) {
            case KitNotes.NEW: return "Novo";
            case KitNotes.GAME: return "Versão do jogo";
            case KitNotes.FIXED: return "Fixo";
            case KitNotes.CHANGED: return "Mudado";
            case KitNotes.SHADERS: return "Shaders";
            case KitNotes.NOT: return mod ? "Não está nele" : "Não está mais nele";
            default: return "";
        }
    }

    /** "2026-11-30" as "30 November" (this year) or "30 November 2025" */
    static String day(String iso) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(iso);
            String f = d.getYear() == java.time.LocalDate.now().getYear() ? "d MMMM" : "d 'de' MMMM 'de' yyyy";
            return d.format(java.time.format.DateTimeFormatter.ofPattern(f, java.util.Locale.forLanguageTag("pt-BR")));
        } catch (RuntimeException e) { return null; }
    }

    /** Settings › App › Updates › Mod kits, in an APK that brings its build kits: downloads of newer mod kits, a check now, and Use a kit file… */
    static View modRow(Activity a) {
        PUi.Setting r = new PUi.Setting(a, "", "Kits de mod", null).chevron(a);
        Runnable line = () -> r.value(Kits.allowed(a) ? "Os mais novos são baixados quando houver internet" : "Desligado, nada é baixado");
        line.run();
        r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> modSheet(a, line)));
        return r.view;
    }

    private static void modSheet(Activity a, Runnable changed) {
        Sheet.Body wrap = new Sheet.Body(a);
        wrap.text("Um kit de mod converte um mod inteiro, como o CTGP Deluxe, para a sua versão do jogo. O app já traz kits de mod. Versões novas são baixadas "
                + "só quando você permite, e um mod instalado só muda quando você atualiza em Mods e trapaças do jogo.");
        android.widget.Switch allow = new android.widget.Switch(a);
        allow.setText(PUi.joined("Baixar kits de mod", "Da internet. Desligado, nada é baixado"));
        allow.setChecked(Kits.allowed(a));
        allow.setMinHeight(PUi.dp(a, 48));
        wrap.group(allow);
        TextView state = PUi.body(a, "");
        state.setVisibility(View.GONE);
        wrap.add(state, Sheet.NOTE);
        PUi.Setting check = new PUi.Setting(a, "", "Procurar agora", null).chevron(a);
        Runnable show = () -> { boolean on = Kits.allowed(a); check.view.setEnabled(on); check.view.setAlpha(on ? 1f : 0.4f); };
        Runnable look = () -> {
            state.setText("Procurando.");
            state.setVisibility(View.VISIBLE);
            android.content.Context app = a.getApplicationContext();
            new Thread(() -> {
                int before = ModKits.count(app);
                boolean ok = ModKits.refresh(app, s -> android.util.Log.i("peanuts", s));
                boolean more = ModKits.count(app) > before;
                a.runOnUiThread(() -> state.setText(!ok ? "Não foi possível baixar a lista de kits de mod. Os que estão neste aparelho ficam como estão."
                        : more ? "Pronto. Há um kit de mod mais novo. Mods e trapaças do jogo mostra." : "Pronto. Não há kit de mod mais novo."));
            }, "mod-kits").start();
        };
        check.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> look.run()));
        show.run();
        allow.setOnCheckedChangeListener((x, on) -> {
            Haptics.play(x, Haptics.Word.CLICK);
            boolean now = Kits.allow(a, on);
            KitsAhead.schedule(a);   // off: cancels the checks
            if (now) look.run(); else state.setVisibility(View.GONE);
            show.run(); changed.run();
        });
        Icons.tile((TextView) check.view.getChildAt(0), "update");
        wrap.row(check.view);
        PUi.Setting file = new PUi.Setting(a, "", "Usar um arquivo de kit…", Haptics.on(Haptics.Word.TICK, v -> KitImportUi.pick(a, null)))
                .value("Um kit de mod baixado em outro aparelho").chevron(a);
        Icons.tile((TextView) file.view.getChildAt(0), "folder");
        wrap.row(file.view);
        PUi.sheet(a, "Kits de mod", wrap).setPositiveButton("Pronto", null).show();
    }

    private static void syncPnkFeed(Activity a, Runnable onDone) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        android.app.AlertDialog d = new Sheet(a)
                .setTitle("Procurando kits")
                .setMessage("Olhando a lista de kits assinados.")
                .setNegativeButton("Cancelar", (x, w) -> cancelled.set(true))
                .setOnCancelListener(x -> cancelled.set(true))
                .show();
        Context app = a.getApplicationContext();
        new Thread(() -> {
            PnkFeedClient.FeedSnapshot snap = PnkFeedClient.syncFeed(app, new PnkFeedClient.Progress() {
                @Override public void at(long done, long total) {
                    a.runOnUiThread(() -> {
                        if (a.isFinishing() || a.isDestroyed() || !d.isShowing()) return;
                        String msg = total > 0
                                ? "Baixado " + BuildLogBundle.size(done) + " de " + BuildLogBundle.size(total) + "."
                                : "Baixado " + BuildLogBundle.size(done) + ".";
                        Sheet.message(d, msg);
                    });
                }

                @Override public boolean stopped() {
                    return cancelled.get();
                }
            });
            if (snap.signatureVerified) {
                cacheSnapshot(snap);
            } else {
                invalidateFeedCache();
            }
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                safeDismiss(a, d);
                if (cancelled.get()) return;
                Library.kitsChanged();
                if (snap.signatureVerified && snap.error == null) {
                    Toasts.makeText(a, "Lista de kits atualizada (número " + snap.feedSerial + ").", Toast.LENGTH_SHORT).show();
                } else {
                    new Sheet(a).setTitle("Busca de kits")
                            .setMessage(snap.error != null ? snap.error : "A lista não passou na conferência.")
                            .setPositiveButton("OK", null)
                            .show();
                }
                if (onDone != null) onDone.run();
            });
        }, "pnk-feed-sync").start();
    }

    /** What an unsigned build kit means, in the question about one (KitImportUi) */
    static final String UNSIGNED_WARNING = "Um kit sem assinatura é um arquivo que não está na lista de kits, feito por outra pessoa ou por você. Ninguém conferiu. "
            + "Ele pode fazer aquele jogo montar ou rodar errado. Não pode trazer código, mas pode mudar onde o app age no código daquele jogo, "
            + "e só daquele jogo. Cada arquivo pergunta antes de ser usado, "
            + "e os jogos que usam um dizem Kit sem assinatura no cartão, na página e nos registros.";

    /**
     * Allow unsigned build kits (BUILD-KITS.md, "Unsigned kits"): off by default; on asks once more with the warning. Off again deletes nothing: the kits stay,
     * unused. Remove unsigned kits when there are any. Only here and in Use a kit file…'s question: the control interface has no way to either
     */
    private static void unsignedRows(Activity a, Sheet.Body wrap, Runnable changed) {
        android.widget.Switch sw = new android.widget.Switch(a);
        sw.setText(PUi.joined("Permitir kits sem assinatura", "Desligado: só kits da lista. " + UNSIGNED_WARNING));
        sw.setChecked(Kits.unsignedAllowed(a));
        sw.setMinHeight(PUi.dp(a, 48));
        wrap.group(sw);
        java.util.List<String> games = Kits.unsignedGames(a);
        PUi.Setting remove = new PUi.Setting(a, "", "Tirar os kits sem assinatura", null).chevron(a)
                .value(games.size() == 1 ? "1 jogo tem um" : games.size() + " jogos têm um");
        Icons.tile((TextView) remove.view.getChildAt(0), "close");
        remove.view.setVisibility(games.isEmpty() ? View.GONE : View.VISIBLE);
        remove.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> new Sheet(a).setTitle("Tirar os kits sem assinatura?")
                .setMessage("Os jogos que usam um voltam ao kit assinado. Um jogo que só existe por um kit desses sai da lista na próxima abertura. As montagens ficam.")
                .setPositiveButton("Tirar", (d, w) -> { Kits.removeUnsigned(a); remove.view.setVisibility(View.GONE); changed.run(); Library.kitsChanged(); })
                .setNegativeButton("Cancelar", null).show()));
        wrap.row(remove.view);
        boolean[] quiet = {false};
        sw.setOnCheckedChangeListener((x, on) -> {
            if (quiet[0]) return;
            Haptics.play(x, Haptics.Word.CLICK);
            if (!on) {
                Kits.allowUnsigned(a, false);
                if (!Kits.unsignedGames(a).isEmpty())
                    new Sheet(a).setTitle("Kits sem assinatura desligados")
                            .setMessage("Os kits sem assinatura ficam neste aparelho, sem uso. Os jogos montados com um precisam de um assinado: monte de novo. Um jogo que só existe por um kit desses "
                                    + "deixa de ser aceito na próxima abertura do app.").setPositiveButton("OK", null).show();
                changed.run();
                Library.kitsChanged();
                return;
            }
            new Sheet(a).setTitle("Permitir kits sem assinatura?").setMessage(UNSIGNED_WARNING)
                    .setPositiveButton("Permitir", (d, w) -> { Kits.allowUnsigned(a, true); changed.run(); Library.kitsChanged(); })
                    .setNegativeButton("Cancelar", null)
                    .setOnDismissListener(d -> { quiet[0] = true; sw.setChecked(Kits.unsignedAllowed(a)); quiet[0] = false; })
                    .show();
        });
    }

    /** The player's download (KitsAhead.start; the run going on when there is one), in its dialog; after (or null): when the dialog closes. Every tap that starts
     * kit downloads comes here (this sheet, SmallerApp's yes); the daily check and a library scan stay in the background */
    static void download(Activity a, Runnable after) {
        start(a, false);
        progress(a, after);
    }

    /** The player's run: what it brings for games without a kit is put in place at its end, also when the page is closed */
    static void start(Activity a, boolean mobile) {
        Context app = a.getApplicationContext();
        KitsAhead.start(app, mobile, () -> KitWork.place(app));
    }

    private static android.app.AlertDialog shown;   // the download's dialog while it shows: one at a time

    /**
     * The download as it is: the kits on the phone of the kits wanted, their megabytes, the game whose kit downloads now. Hide leaves it running (Build kits
     * shows it again while it runs), Cancel stops it. At its end what came, or what stopped it and the way on. after: when it closes
     */
    static void progress(Activity a, Runnable after) {
        if (shown != null && shown.isShowing() && shown.getWindow().getDecorView().isAttachedToWindow()) return;   // (not one of an activity Android made again)
        Sheet.Body box = new Sheet.Body(a);
        TextView head = box.text("");
        head.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        android.widget.ProgressBar bar = PUi.progress(a);
        bar.setMax(1000);
        box.group(bar);
        TextView amount = box.note(""), game = box.note("");
        android.app.AlertDialog d = PUi.sheet(a, "Baixando kits", box).setPositiveButton("Esconder", null).setNegativeButton("Parar", null).show();
        shown = d;
        android.widget.Button yes = d.getButton(android.app.AlertDialog.BUTTON_POSITIVE), no = d.getButton(android.app.AlertDialog.BUTTON_NEGATIVE);
        yes.setFocusedByDefault(true);   // Hide, not Stop
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            Kits.Tally t = KitsAhead.run();
            if (a.isDestroyed() || t == null) { KitsAhead.unlisten(fill[0]); return; }
            boolean on = t.end == null;
            Sheet.title(d, on ? "Baixando kits" : t.end == Kits.Tally.End.METERED ? "Esperando o Wi-Fi" : t.end == Kits.Tally.End.SPACE ? "Falta espaço" : t.end == Kits.Tally.End.OFFLINE ? "Sem internet"
                    : t.end == Kits.Tally.End.ALL || t.end == Kits.Tally.End.STOPPED || t.end == Kits.Tally.End.OFF ? "Kits de montagem" : t.failed == 1 ? "1 kit não pôde ser baixado" : t.failed + " kits não puderam ser baixados");
            amount.setVisibility(on && t.of > 0 ? View.VISIBLE : View.GONE);
            game.setVisibility(on ? View.VISIBLE : View.GONE);
            bar.setIndeterminate(on && t.of == 0);
            bar.setProgress(t.permille());
            bar.setVisibility(on || t.end != Kits.Tally.End.OFF && t.of > 0 ? View.VISIBLE : View.GONE);
            if (on) {
                head.setText(t.stop ? "Parando." : t.of == 0 ? "Vendo quais kits faltam." : t.have + " de " + t.of + " kits");
                amount.setText(BuildLogBundle.size(t.bytes()) + " de " + BuildLogBundle.size(t.ofBytes));
                game.setText("Continua se você sair desta página ou fechar o app. O quadro em cima mostra o andamento.");
                button(yes, "Esconder", d::dismiss);
                button(no, "Parar", t.stop ? null : () -> { KitsAhead.stop(a); fill[0].run(); });
            } else {
                long[] s = t.of > 0 ? new long[] {t.have, t.of, t.haveBytes, t.ofBytes} : Kits.status(a, KitsAhead.wanted(a));
                String here = s[0] + " de " + s[1] + " kits já estão aqui e podem ser usados.";
                Runnable again = () -> { start(a, false); fill[0].run(); };
                switch (t.end) {
                    case ALL:
                        head.setText(s[1] == 0 ? "Nenhum dos seus jogos tem kit para baixar ainda." : "Todos " + s[1] + " kits estão neste aparelho (" + BuildLogBundle.size(s[2]) + ").");
                        button(yes, "Pronto", d::dismiss); button(no, null, null);
                        if (s[1] > 0) bar.postDelayed(() -> { if (!a.isDestroyed() && d.isShowing()) d.dismiss(); }, 1500);   // nothing left to decide: it closes itself
                        break;
                    case METERED:
                        head.setText("Não há Wi-Fi, e Usar dados móveis está desligado. " + BuildLogBundle.size(t.ofBytes - t.haveBytes) + " estão faltando. " + here);
                        button(yes, "Usar dados móveis desta vez", () -> { start(a, true); fill[0].run(); });
                        button(no, "Esperar o Wi-Fi", () -> { KitsAhead.now(a); d.dismiss(); });
                        break;
                    case OFFLINE:
                        head.setText("Não foi possível alcançar o GitHub, então nada mais foi baixado. Veja a internet e tente de novo. " + here);
                        button(yes, "Tentar de novo", again); button(no, "Fechar", d::dismiss);
                        break;
                    case STOPPED:
                        head.setText("Parado. " + here + " O que estava baixando não ficou guardado.");
                        button(yes, "Continuar", again); button(no, "Fechar", d::dismiss);
                        break;
                    case SPACE:
                        head.setText("Os kits precisam de " + BuildLogBundle.size(t.ofBytes - t.haveBytes) + " a mais do que há livre neste aparelho. " + here);
                        if (PeanutsPrefs.kitsAhead(a).equals("all")) { button(yes, "Só os meus jogos", () -> { PeanutsPrefs.kitsAhead(a, "mine"); again.run(); }); button(no, "Fechar", d::dismiss); }
                        else { button(yes, "Fechar", d::dismiss); button(no, null, null); }
                        break;
                    case OFF:
                        head.setText("O download está desligado, então nada é baixado.");
                        button(yes, "Fechar", d::dismiss); button(no, null, null);
                        break;
                    default:
                        head.setText("A conexão com o GitHub caiu. Nada pela metade fica neste aparelho. " + here);
                        button(yes, "Tentar de novo", again); button(no, "Fechar", d::dismiss);
                        break;
                }
            }
            View f = d.getCurrentFocus();
            if (f == null || !f.isShown() || !f.isEnabled()) yes.requestFocus();   // a controller keeps a button to press
        };
        KitsAhead.listen(fill[0]);
        d.setOnDismissListener(x -> { KitsAhead.unlisten(fill[0]); if (shown == d) shown = null; if (after != null) after.run(); });
        fill[0].run();
    }

    /** One of the dialog's buttons as the state wants it: its word and what it does; label null: hidden, r null: shown, not pressable */
    private static void button(android.widget.Button b, String label, Runnable r) {
        b.setVisibility(label == null ? View.GONE : View.VISIBLE);
        if (label != null) b.setText(label);
        b.setEnabled(r != null);
        b.setOnClickListener(r == null ? null : Haptics.on(Haptics.Word.TICK, v -> r.run()));
    }
}
