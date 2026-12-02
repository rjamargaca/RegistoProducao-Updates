package pt.registoproducao.app;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final String UPDATE_URL =
            "https://api.github.com/repos/rjamargaca/RegistoProducao-Updates/releases/latest";
    private static final int REQ_PHOTO = 91, REQ_CSV = 10, REQ_BACKUP = 11, REQ_RESTORE = 12;
    private static final Locale PT = Locale.forLanguageTag("pt-PT");
    private static final String[] SHIFT_NAMES = {"Manhã", "Tarde", "Noite"};
    private static final String[] SHIFT_ICONS = {"sun", "sunset", "moon"};
    private static final int[] SHIFT_COLORS = {Ui.ORANGE, Ui.PINK, Ui.INDIGO};
    private static final String[] DEFAULT_STARTS = {"06:00", "14:00", "22:00"};
    private static final String[] DEFAULT_ENDS = {"14:30", "22:30", "06:30"};
    private static final String[] TAB_TITLES = {"Início", "Calendário", "Trabalho", "Notas", "Avisos"};
    private static final String[] TAB_ICONS = {"home", "calendar", "work", "note", "bell"};
    private static final String[] PRIORITIES = {"Baixa", "Normal", "Alta"};

    private ProductionDb db;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // Navegação
    private int tab = 0;
    private Runnable current;
    private final Deque<Runnable> stack = new ArrayDeque<>();
    private Runnable onLeave;
    private ScrollView scroll;
    private LinearLayout tabBar;
    private int insetTop, insetBottom;

    // Relógio
    private Runnable tick;

    // Estado dos ecrãs
    private Calendar month = Calendar.getInstance();
    private String selectedDay;
    private int statsMode = 0, statsOffset = 0;
    private String workFilter = "", noteFilter = "";
    private final List<String> notePhotos = new ArrayList<>();
    private String pendingPhoto;
    private Runnable afterPhoto;

    // ======================================================================
    // Ciclo de vida
    // ======================================================================

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.init(this);
        db = new ProductionDb(this);
        prefs = getSharedPreferences("organizador", MODE_PRIVATE);
        int ai = prefs.getInt("accent", 0);
        Ui.accent = Ui.ACCENTS[Math.max(0, Math.min(Ui.ACCENTS.length - 1, ai))];
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(0xFF0B0B0C);
        selectedDay = today();
        if (state != null) pendingPhoto = state.getString("pendingPhoto");
        switchTab(0);
        autoCheckUpdate();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pendingPhoto != null) out.putString("pendingPhoto", pendingPhoto);
    }

    @Override
    protected void onResume() {
        super.onResume();
        startTick();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (tickLoop != null) handler.removeCallbacks(tickLoop);
    }

    @Override
    public void onBackPressed() {
        back();
    }

    // ======================================================================
    // Navegação e estrutura de página
    // ======================================================================

    private void switchTab(int t) {
        leave();
        tab = t;
        stack.clear();
        Runnable root;
        switch (t) {
            case 1: root = this::calendar; break;
            case 2: root = this::workHome; break;
            case 3: root = this::notes; break;
            case 4: root = this::notices; break;
            default: root = this::home;
        }
        render(root);
    }

    private void go(Runnable screen) {
        leave();
        if (current != null) stack.push(current);
        render(screen);
    }

    private void back() {
        leave();
        if (!stack.isEmpty()) render(stack.pop());
        else if (tab != 0) switchTab(0);
        else finish();
    }

    private void leave() {
        if (onLeave != null) {
            Runnable r = onLeave;
            onLeave = null;
            r.run();
        }
    }

    private void render(Runnable screen) {
        current = screen;
        tick = null;
        notePhotosPanel = null;
        noteShare = null;
        screen.run();
        startTick();
    }

    /** Volta a desenhar o ecrã atual mantendo a posição do scroll. */
    private void refresh() {
        final int y = scroll != null ? scroll.getScrollY() : 0;
        if (current != null) {
            onLeave = null;
            render(current);
        }
        if (scroll != null) scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void startTick() {
        if (tickLoop != null) handler.removeCallbacks(tickLoop);
        tickLoop = null;
        if (tick == null) return;
        final Runnable t = tick;
        tickLoop = new Runnable() {
            @Override
            public void run() {
                t.run();
                handler.postDelayed(this, 10_000);
            }
        };
        handler.post(tickLoop);
    }

    private Runnable tickLoop;

    /**
     * Cria o esqueleto de uma página: barra de navegação (opcional), título grande,
     * corpo deslizável e barra de separadores no fundo. Devolve o corpo.
     */
    private LinearLayout page(String title, String backLabel, View right) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout col = Ui.vbox();
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout nav = Ui.hbox();
        nav.setMinimumHeight(Ui.dp(44));
        nav.setPadding(Ui.dp(8), 0, Ui.dp(16), 0);
        if (backLabel != null) {
            LinearLayout b = Ui.hbox();
            b.setPadding(0, Ui.dp(6), Ui.dp(10), Ui.dp(6));
            Icon ic = Ui.icon("back", Ui.accent, 22);
            ic.setStroke(2.4f);
            b.addView(ic);
            b.addView(Ui.text(backLabel, 17, Ui.accent));
            b.setOnClickListener(v -> back());
            nav.addView(b);
        }
        nav.addView(new View(this), Ui.weight(1));
        if (right != null) nav.addView(right);
        col.addView(nav, Ui.match());

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout body = Ui.vbox();
        body.setPadding(0, 0, 0, Ui.dp(28));
        TextView t = Ui.bold(title, 34, Ui.LABEL);
        t.setLayoutParams(Ui.margins(Ui.match(), 16, 2, 16, 8));
        body.addView(t);
        scroll.addView(body);
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        tabBar = buildTabBar();
        col.addView(tabBar, Ui.match());

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, ime;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                android.graphics.Insets im = insets.getInsets(WindowInsets.Type.ime());
                top = sys.top;
                bottom = sys.bottom;
                ime = im.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getStableInsetBottom();
                ime = Math.max(0, insets.getSystemWindowInsetBottom() - bottom);
            }
            insetTop = top;
            insetBottom = bottom;
            col.setPadding(0, top, 0, 0);
            tabBar.setPadding(0, Ui.dp(6), 0, Ui.dp(4) + bottom);
            tabBar.setVisibility(ime > 0 ? View.GONE : View.VISIBLE);
            scroll.setPadding(0, 0, 0, ime > 0 ? Math.max(0, ime - bottom) : 0);
            return insets;
        });
        col.setPadding(0, insetTop, 0, 0);
        tabBar.setPadding(0, Ui.dp(6), 0, Ui.dp(4) + insetBottom);
        setContentView(root);
        root.requestApplyInsets();
        return body;
    }

    private LinearLayout buildTabBar() {
        LinearLayout bar = Ui.hbox();
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF20B0B0C);
        int hair = Math.max(1, Ui.dp(0.5f));
        bg.setStroke(hair, Ui.SEP);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{bg});
        ld.setLayerInset(0, -hair, 0, -hair, -hair); // só a linha de cima fica visível
        bar.setBackground(ld);
        for (int i = 0; i < TAB_TITLES.length; i++) {
            final int idx = i;
            boolean on = i == tab;
            int color = on ? Ui.accent : Ui.GRAY;
            LinearLayout item = Ui.vbox();
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            Icon ic = Ui.icon(TAB_ICONS[i], color, 25);
            ic.setStroke(on ? 2.2f : 1.8f);
            item.addView(ic);
            TextView l = Ui.medium(TAB_TITLES[i], 10, color);
            l.setPadding(0, Ui.dp(3), 0, 0);
            item.addView(l);
            item.setOnClickListener(v -> {
                Ui.haptic(v);
                if (idx == tab && stack.isEmpty()) {
                    if (scroll != null) scroll.smoothScrollTo(0, 0);
                } else {
                    switchTab(idx);
                }
            });
            bar.addView(item, Ui.weight(1));
        }
        return bar;
    }

    // ======================================================================
    // INÍCIO
    // ======================================================================

    private void home() {
        String greeting;
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        greeting = h < 6 ? "Boa noite" : h < 13 ? "Bom dia" : h < 20 ? "Boa tarde" : "Boa noite";
        LinearLayout body = page(greeting, null, Ui.circleButton("gear", Ui.accent, v -> go(this::settings)));

        TextView date = Ui.medium(cap(fmt(new Date(), "EEEE, d 'de' MMMM")), 15, Ui.GRAY);
        date.setLayoutParams(Ui.margins(Ui.match(), 16, 0, 16, 14));
        body.addView(date, 1);

        // Cartão do relógio
        LinearLayout clock = Ui.vbox();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1E1F22, 0xFF121214});
        g.setCornerRadius(Ui.dp(22));
        g.setStroke(Ui.dp(1), 0xFF26272B);
        clock.setBackground(g);
        clock.setPadding(Ui.dp(20), Ui.dp(18), Ui.dp(20), Ui.dp(18));
        LinearLayout top = Ui.hbox();
        TextView lbl = Ui.medium("O TEU DIA", 12, Ui.GRAY);
        lbl.setLetterSpacing(0.12f);
        top.addView(lbl, Ui.weight(1));
        top.addView(Ui.pill("Calendário", Ui.CELL2, Ui.accent, v -> switchTab(1)));
        clock.addView(top);
        TextView time = Ui.text(fmt(new Date(), "HH:mm"), 64, Ui.accent);
        time.setTypeface(android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL));
        time.setPadding(0, Ui.dp(4), 0, Ui.dp(10));
        clock.addView(time);

        // Faixa da semana
        LinearLayout week = Ui.hbox();
        Calendar c = Calendar.getInstance();
        int dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // 0 = segunda
        c.add(Calendar.DAY_OF_MONTH, -dow);
        String[] wd = {"S", "T", "Q", "Q", "S", "S", "D"};
        String td = today();
        for (int i = 0; i < 7; i++) {
            String day = iso(c.getTime());
            boolean isToday = day.equals(td);
            LinearLayout d = Ui.vbox();
            d.setGravity(Gravity.CENTER_HORIZONTAL);
            d.setPadding(0, Ui.dp(7), 0, Ui.dp(7));
            d.addView(Ui.medium(wd[i], 11, isToday ? Ui.onAccent() : Ui.GRAY));
            TextView n = Ui.bold(String.valueOf(c.get(Calendar.DAY_OF_MONTH)), 17, isToday ? Ui.onAccent() : Ui.LABEL);
            n.setPadding(0, Ui.dp(4), 0, Ui.dp(3));
            d.addView(n);
            View dot = new View(this);
            dot.setBackground(Ui.oval(hasNotice(day) ? (isToday ? Ui.onAccent() : Ui.accent) : Color.TRANSPARENT));
            d.addView(dot, Ui.lp(Ui.dp(5), Ui.dp(5)));
            d.setBackground(isToday ? Ui.round(Ui.accent, 12) : null);
            d.setOnClickListener(v -> {
                selectedDay = day;
                month = Calendar.getInstance();
                month.setTime(parseIso(day));
                switchTab(1);
            });
            LinearLayout.LayoutParams p = Ui.weight(1);
            p.setMargins(Ui.dp(2), 0, Ui.dp(2), 0);
            week.addView(d, p);
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        clock.addView(week);
        body.addView(clock, Ui.margins(Ui.match(), 16, 0, 16, 0));

        // Turno em curso
        final List<Runnable> ticks = new ArrayList<>();
        ticks.add(() -> time.setText(fmt(new Date(), "HH:mm")));
        try (Cursor s = db.openShifts()) {
            if (s.moveToFirst()) {
                long id = s.getLong(s.getColumnIndexOrThrow("id"));
                String name = s.getString(s.getColumnIndexOrThrow("turno"));
                String sd = s.getString(s.getColumnIndexOrThrow("data"));
                String st = s.getString(s.getColumnIndexOrThrow("inicio"));
                String en = s.getString(s.getColumnIndexOrThrow("fim"));
                int open = s.getInt(s.getColumnIndexOrThrow("abertas"));
                body.addView(Ui.sectionHeader("Turno em curso"));
                body.addView(activeShiftCard(id, name, sd, st, en, open, ticks));
            }
        }
        tick = () -> {
            for (Runnable r : ticks) r.run();
        };

        // Produção de hoje
        int[] t = totalsFor(today(), today());
        body.addView(Ui.sectionHeader("Produção de hoje"));
        LinearLayout tiles = Ui.hbox();
        tiles.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        tiles.addView(tile("Feitas", String.valueOf(t[0]), Ui.accent, "box"), tileLp(0));
        tiles.addView(tile("Defeito", String.valueOf(t[1]), Ui.RED, "close"), tileLp(8));
        tiles.addView(tile("Obras", String.valueOf(t[2]), Ui.BLUE, "check"), tileLp(8));
        body.addView(tiles, Ui.match());

        // Agenda de hoje
        body.addView(Ui.sectionHeader("Para hoje"));
        LinearLayout grp = Ui.group();
        addNoticeRows(grp, today(), true);
        Ui.addRow(grp, Ui.row("plus", Ui.accent, "Novo aviso", null, null, false,
                v -> noticeSheet(-1, today())), 0);
        body.addView(grp);

        // Atalhos
        body.addView(Ui.sectionHeader("Atalhos"));
        LinearLayout sc = Ui.group();
        Ui.addRow(sc, Ui.row("play", Ui.GREEN, "Iniciar turno", null, null, true, v -> startShiftSheet()), 59);
        Ui.addRow(sc, Ui.row("note", Ui.YELLOW, "Nova nota", null, null, true, v -> {
            tab = 3;
            stack.clear();
            current = this::notes;
            go(() -> noteEditor(-1));
        }), 59);
        Ui.addRow(sc, Ui.row("chart", Ui.PURPLE, "Estatísticas", null, null, true, v -> go(this::stats)), 59);
        body.addView(sc);
    }

    private View activeShiftCard(long id, String name, String date, String start, String end, int open,
                                 List<Runnable> ticks) {
        LinearLayout card = Ui.vbox();
        card.setBackground(Ui.pressable(Ui.CELL, 14));
        card.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
        LinearLayout head = Ui.hbox();
        head.addView(Ui.badge(shiftIcon(name), shiftColor(name)));
        LinearLayout tx = Ui.vbox();
        tx.setPadding(Ui.dp(12), 0, 0, 0);
        tx.addView(Ui.bold("Turno da " + name, 17, Ui.LABEL));
        tx.addView(Ui.text(prettyDate(date) + " • " + start + "–" + end, 14, Ui.LABEL2));
        head.addView(tx, Ui.weight(1));
        TextView cnt = Ui.pill(open + (open == 1 ? " obra" : " obras"), Ui.alpha(Ui.ORANGE, 0.18f), Ui.ORANGE, v -> go(() -> showShift(id)));
        head.addView(cnt);
        card.addView(head);

        // Barra de progresso do turno
        long[] win = shiftWindow(date, start, end);
        if (win != null) {
            FrameLayout track = new FrameLayout(this);
            track.setBackground(Ui.round(Ui.CELL2, 3));
            View fill = new View(this);
            fill.setBackground(Ui.round(Ui.accent, 3));
            track.addView(fill, new FrameLayout.LayoutParams(0, Ui.dp(6)));
            card.addView(track, Ui.margins(Ui.lp(-1, Ui.dp(6)), 0, 14, 0, 6));
            LinearLayout lab = Ui.hbox();
            TextView left = Ui.text("", 13, Ui.GRAY);
            TextView right = Ui.text("", 13, Ui.GRAY);
            lab.addView(left, Ui.weight(1));
            lab.addView(right);
            card.addView(lab);
            Runnable upd = () -> {
                long now = System.currentTimeMillis();
                float pr = Math.max(0f, Math.min(1f, (now - win[0]) / (float) (win[1] - win[0])));
                int w = track.getWidth();
                ViewGroup.LayoutParams lp = fill.getLayoutParams();
                lp.width = Math.round(w * pr);
                fill.setLayoutParams(lp);
                if (now < win[0]) {
                    left.setText("Começa às " + start);
                    right.setText("");
                } else if (now > win[1]) {
                    left.setText("Turno terminado");
                    right.setText("fecha as obras em curso");
                } else {
                    left.setText(duration(now - win[0]) + " decorridos");
                    right.setText("faltam " + duration(win[1] - now));
                }
            };
            track.post(upd);
            ticks.add(upd);
        }
        card.setOnClickListener(v -> {
            Ui.haptic(v);
            go(() -> showShift(id));
        });
        LinearLayout.LayoutParams p = Ui.margins(Ui.match(), 16, 0, 16, 0);
        card.setLayoutParams(p);
        return card;
    }

    private View tile(String label, String value, int color, String iconName) {
        LinearLayout t = Ui.vbox();
        t.setBackground(Ui.round(Ui.CELL, 14));
        t.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(12), Ui.dp(12));
        LinearLayout h = Ui.hbox();
        h.addView(Ui.icon(iconName, color, 15));
        TextView l = Ui.medium(label, 13, color);
        l.setPadding(Ui.dp(5), 0, 0, 0);
        h.addView(l);
        t.addView(h);
        TextView v = Ui.bold(value, 26, Ui.LABEL);
        v.setPadding(0, Ui.dp(8), 0, 0);
        t.addView(v);
        return t;
    }

    private LinearLayout.LayoutParams tileLp(int leftDp) {
        LinearLayout.LayoutParams p = Ui.weight(1);
        p.leftMargin = Ui.dp(leftDp);
        return p;
    }

    // ======================================================================
    // DEFINIÇÕES
    // ======================================================================

    private void settings() {
        LinearLayout body = page("Definições", "Início", null);

        body.addView(Ui.sectionHeader("Cor de destaque"));
        LinearLayout g = Ui.group();
        LinearLayout sw = Ui.hbox();
        sw.setPadding(Ui.dp(12), Ui.dp(14), Ui.dp(12), Ui.dp(10));
        int cur = prefs.getInt("accent", 0);
        for (int i = 0; i < Ui.ACCENTS.length; i++) {
            final int idx = i;
            LinearLayout col = Ui.vbox();
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout circ = new FrameLayout(this);
            GradientDrawable o = Ui.oval(Ui.ACCENTS[i]);
            if (i == cur) o.setStroke(Ui.dp(3), Color.WHITE);
            circ.setBackground(o);
            if (i == cur) {
                Icon ck = new Icon(this, "check", Color.BLACK);
                ck.setStroke(2.6f);
                circ.addView(ck, new FrameLayout.LayoutParams(Ui.dp(18), Ui.dp(18), Gravity.CENTER));
            }
            col.addView(circ, Ui.lp(Ui.dp(38), Ui.dp(38)));
            TextView n = Ui.text(Ui.ACCENT_NAMES[i], 11, i == cur ? Ui.LABEL : Ui.GRAY);
            n.setPadding(0, Ui.dp(6), 0, 0);
            col.addView(n);
            col.setOnClickListener(v -> {
                Ui.haptic(v);
                prefs.edit().putInt("accent", idx).apply();
                Ui.accent = Ui.ACCENTS[idx];
                refresh();
            });
            sw.addView(col, Ui.weight(1));
        }
        g.addView(sw, Ui.match());
        body.addView(g);

        body.addView(Ui.sectionHeader("Horários dos turnos"));
        LinearLayout sg = Ui.group();
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            String[] se = shiftTimes(i);
            Ui.addRow(sg, Ui.row(SHIFT_ICONS[i], SHIFT_COLORS[i], SHIFT_NAMES[i], null, se[0] + "–" + se[1], true,
                    v -> shiftTimesSheet(idx)), 59);
        }
        body.addView(sg);
        body.addView(Ui.sectionFooter("Horas propostas quando inicias um turno. Podes sempre ajustá-las."));

        body.addView(Ui.sectionHeader("Dados"));
        LinearLayout dg = Ui.group();
        Ui.addRow(dg, Ui.row("share", Ui.GREEN, "Exportar para Excel (CSV)", null, null, true, v -> exportCsv()), 59);
        Ui.addRow(dg, Ui.row("download", Ui.BLUE, "Criar cópia de segurança", null, null, true, v -> backup()), 59);
        Ui.addRow(dg, Ui.row("upload", Ui.ORANGE, "Restaurar cópia de segurança", null, null, true,
                v -> Ui.confirm("Restaurar substitui todos os turnos, obras, notas e avisos atuais pelos da cópia.",
                        "Escolher ficheiro", this::restore)), 59);
        body.addView(dg);
        body.addView(Ui.sectionFooter("A cópia inclui turnos, obras, notas, fotografias, avisos e definições num único ficheiro .json."));

        body.addView(Ui.sectionHeader("Sobre"));
        LinearLayout ag = Ui.group();
        Ui.addRow(ag, Ui.row("doc", Ui.GRAY, "Versão", null, versionName(), false, null), 59);
        Ui.addRow(ag, Ui.row("refresh", Ui.accent == Ui.ACCENTS[0] ? Ui.BLUE : Ui.accent, "Procurar atualizações",
                null, null, true, v -> checkUpdate(true)), 59);
        body.addView(ag);
    }

    private void shiftTimesSheet(int idx) {
        String[] se = shiftTimes(idx);
        final String[] val = {se[0], se[1]};
        LinearLayout c = Ui.vbox();
        LinearLayout g = Ui.group();
        TextView[] vals = new TextView[2];
        String[] labels = {"Início", "Fim"};
        for (int i = 0; i < 2; i++) {
            final int k = i;
            LinearLayout r = Ui.row(null, 0, labels[i], null, val[i], false, null);
            vals[i] = (TextView) r.getChildAt(r.getChildCount() - 1);
            vals[i].setTextColor(Ui.accent);
            r.setBackground(Ui.pressable(Ui.CELL, 0));
            r.setOnClickListener(v -> pickTime(val[k], t -> {
                val[k] = t;
                vals[k].setText(t);
            }));
            Ui.addRow(g, r, 16);
        }
        c.addView(g);
        Dialog[] d = new Dialog[1];
        d[0] = Ui.sheet("Turno da " + SHIFT_NAMES[idx], c, "Guardar", () -> {
            prefs.edit().putString("shift_" + idx, val[0] + "-" + val[1]).apply();
            d[0].dismiss();
            refresh();
        });
        d[0].show();
    }

    private String[] shiftTimes(int i) {
        String s = prefs.getString("shift_" + i, null);
        if (s != null && s.matches("\\d\\d:\\d\\d-\\d\\d:\\d\\d")) return s.split("-");
        return new String[]{DEFAULT_STARTS[i], DEFAULT_ENDS[i]};
    }

    // ======================================================================
    // CALENDÁRIO
    // ======================================================================

    private void calendar() {
        LinearLayout body = page("Calendário", null,
                Ui.pill("Hoje", Ui.CELL2, Ui.accent, v -> {
                    month = Calendar.getInstance();
                    selectedDay = today();
                    refresh();
                }));

        LinearLayout card = Ui.vbox();
        card.setBackground(Ui.round(Ui.CELL, 16));
        card.setPadding(Ui.dp(10), Ui.dp(12), Ui.dp(10), Ui.dp(12));

        LinearLayout head = Ui.hbox();
        head.setPadding(Ui.dp(8), 0, 0, Ui.dp(10));
        head.addView(Ui.bold(cap(fmt(month.getTime(), "MMMM yyyy")), 19, Ui.LABEL), Ui.weight(1));
        FrameLayout prev = Ui.circleButton("back", Ui.accent, v -> {
            month.add(Calendar.MONTH, -1);
            refresh();
        });
        FrameLayout next = Ui.circleButton("chevron", Ui.accent, v -> {
            month.add(Calendar.MONTH, 1);
            refresh();
        });
        head.addView(prev);
        View gap = new View(this);
        head.addView(gap, Ui.lp(Ui.dp(10), 1));
        head.addView(next);
        card.addView(head);

        LinearLayout wd = Ui.hbox();
        for (String s : new String[]{"SEG", "TER", "QUA", "QUI", "SEX", "SÁB", "DOM"}) {
            TextView t = Ui.medium(s, 11, Ui.GRAY);
            t.setGravity(Gravity.CENTER);
            wd.addView(t, Ui.weight(1));
        }
        card.addView(wd);

        Calendar c = (Calendar) month.clone();
        c.set(Calendar.DAY_OF_MONTH, 1);
        int offset = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int days = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        String td = today();
        int cell = 0;
        LinearLayout row = null;
        int rows = (int) Math.ceil((offset + days) / 7.0);
        for (int i = 0; i < rows * 7; i++) {
            if (i % 7 == 0) {
                row = Ui.hbox();
                row.setPadding(0, Ui.dp(4), 0, 0);
                card.addView(row);
            }
            int dayNum = i - offset + 1;
            FrameLayout f = new FrameLayout(this);
            if (dayNum >= 1 && dayNum <= days) {
                c.set(Calendar.DAY_OF_MONTH, dayNum);
                String day = iso(c.getTime());
                boolean sel = day.equals(selectedDay), isToday = day.equals(td);
                LinearLayout inner = Ui.vbox();
                inner.setGravity(Gravity.CENTER);
                TextView n = (sel || isToday) ? Ui.bold(String.valueOf(dayNum), 18, Ui.LABEL)
                        : Ui.text(String.valueOf(dayNum), 18, Ui.LABEL);
                n.setGravity(Gravity.CENTER);
                FrameLayout circle = new FrameLayout(this);
                if (sel) {
                    circle.setBackground(Ui.oval(isToday ? Ui.accent : Color.WHITE));
                    n.setTextColor(isToday ? Ui.onAccent() : Color.BLACK);
                } else if (isToday) {
                    n.setTextColor(Ui.accent);
                }
                circle.addView(n, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
                inner.addView(circle, Ui.lp(Ui.dp(38), Ui.dp(38)));
                View dot = new View(this);
                dot.setBackground(Ui.oval(hasNotice(day) ? Ui.GRAY : Color.TRANSPARENT));
                inner.addView(dot, Ui.margins(Ui.lp(Ui.dp(5), Ui.dp(5)), 0, 2, 0, 0));
                f.addView(inner, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
                f.setOnClickListener(v -> {
                    Ui.haptic(v);
                    selectedDay = day;
                    refresh();
                });
            }
            row.addView(f, new LinearLayout.LayoutParams(0, Ui.dp(50), 1));
            cell++;
        }
        body.addView(card, Ui.margins(Ui.match(), 16, 0, 16, 0));

        body.addView(Ui.sectionHeader(cap(fmt(parseIso(selectedDay), "EEEE, d 'de' MMMM"))));
        LinearLayout grp = Ui.group();
        addNoticeRows(grp, selectedDay, false);
        Ui.addRow(grp, Ui.row("plus", Ui.accent, "Nova tarefa ou marcação", null, null, false,
                v -> noticeSheet(-1, selectedDay)), 0);
        body.addView(grp);
    }

    // ======================================================================
    // AVISOS
    // ======================================================================

    private void notices() {
        LinearLayout body = page("Avisos", null, Ui.circleButton("plus", Ui.accent, v -> noticeSheet(-1, today())));
        JSONArray all = entries("avisos");
        String td = today();
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        for (String k : new String[]{"Atrasados", "Hoje", "Próximos", "Concluídos"}) groups.put(k, new ArrayList<>());
        List<Integer> order = sortedNoticeIndexes(all);
        for (int i : order) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            String d = normalDate(o.optString("date"));
            String key = o.optBoolean("done") ? "Concluídos"
                    : d.compareTo(td) < 0 ? "Atrasados" : d.equals(td) ? "Hoje" : "Próximos";
            groups.get(key).add(i);
        }
        boolean any = false;
        for (Map.Entry<String, List<Integer>> e : groups.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            any = true;
            TextView h = Ui.sectionHeader(e.getKey() + "  " + e.getValue().size());
            if (e.getKey().equals("Atrasados")) h.setTextColor(Ui.RED);
            body.addView(h);
            LinearLayout g = Ui.group();
            int shown = 0;
            for (int idx : e.getValue()) {
                if (e.getKey().equals("Concluídos") && shown >= 15) break;
                Ui.addRow(g, noticeRow(all, idx, true), 52);
                shown++;
            }
            body.addView(g);
        }
        if (!any) body.addView(empty("bell", "Sem avisos", "Cria um aviso para te lembrares de tarefas, entregas ou marcações."));
    }

    private List<Integer> sortedNoticeIndexes(JSONArray all) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) idx.add(i);
        idx.sort((a, b) -> {
            JSONObject x = all.optJSONObject(a), y = all.optJSONObject(b);
            String kx = normalDate(x == null ? "" : x.optString("date")) + (x == null ? "" : x.optString("time"));
            String ky = normalDate(y == null ? "" : y.optString("date")) + (y == null ? "" : y.optString("time"));
            return kx.compareTo(ky);
        });
        return idx;
    }

    private void addNoticeRows(LinearLayout g, String day, boolean includeOverdue) {
        JSONArray all = entries("avisos");
        String td = today();
        for (int i : sortedNoticeIndexes(all)) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            String d = normalDate(o.optString("date"));
            boolean overdue = includeOverdue && d.compareTo(td) < 0 && !o.optBoolean("done");
            if (d.equals(day) || overdue) Ui.addRow(g, noticeRow(all, i, overdue), 52);
        }
    }

    /** Linha de aviso com círculo para marcar como feito (como na app Lembretes). */
    private View noticeRow(JSONArray all, int index, boolean showDate) {
        JSONObject o = all.optJSONObject(index);
        boolean done = o.optBoolean("done");
        String pr = o.optString("priority", "Normal");
        LinearLayout r = Ui.hbox();
        r.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11));
        r.setBackground(Ui.pressable(Ui.CELL, 0));

        FrameLayout check = new FrameLayout(this);
        GradientDrawable ring = Ui.oval(done ? Ui.accent : Color.TRANSPARENT);
        if (!done) ring.setStroke(Ui.dp(2), pr.equals("Alta") ? Ui.RED : 0xFF636366);
        check.setBackground(ring);
        if (done) {
            Icon ck = new Icon(this, "check", Ui.onAccent());
            ck.setStroke(3f);
            check.addView(ck, new FrameLayout.LayoutParams(Ui.dp(14), Ui.dp(14), Gravity.CENTER));
        }
        check.setOnClickListener(v -> {
            Ui.haptic(v);
            try {
                o.put("done", !done);
                store("avisos", all);
            } catch (Exception ignored) {
            }
            refresh();
        });
        FrameLayout hit = new FrameLayout(this);
        hit.setPadding(0, 0, Ui.dp(12), 0);
        hit.addView(check, new FrameLayout.LayoutParams(Ui.dp(24), Ui.dp(24), Gravity.CENTER));
        hit.setOnClickListener(v -> check.performClick());
        r.addView(hit);

        LinearLayout tx = Ui.vbox();
        TextView t = Ui.text(o.optString("title"), 17, done ? Ui.GRAY : Ui.LABEL);
        if (done) t.setPaintFlags(t.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        tx.addView(t);
        StringBuilder sub = new StringBuilder();
        String d = normalDate(o.optString("date"));
        if (showDate || !d.equals(today())) sub.append(prettyDate(d));
        String time = o.optString("time");
        if (!time.isEmpty()) sub.append(sub.length() > 0 ? " • " : "").append(time);
        String desc = o.optString("desc");
        if (!desc.isEmpty()) sub.append(sub.length() > 0 ? " • " : "").append(desc);
        if (sub.length() > 0) {
            TextView s = Ui.text(sub.toString(), 14, (!done && d.compareTo(today()) < 0) ? Ui.RED : Ui.LABEL2);
            s.setMaxLines(2);
            s.setPadding(0, Ui.dp(3), 0, 0);
            tx.addView(s);
        }
        r.addView(tx, Ui.weight(1));
        if (!pr.equals("Normal") && !done) {
            Icon f = Ui.icon("flag", pr.equals("Alta") ? Ui.RED : Ui.GRAY, 16);
            r.addView(f);
        }
        r.setOnClickListener(v -> {
            Ui.haptic(v);
            noticeSheet(index, null);
        });
        return r;
    }

    private void noticeSheet(int index, String day) {
        JSONArray all = entries("avisos");
        JSONObject o = index >= 0 ? all.optJSONObject(index) : null;
        final String[] date = {o != null ? normalDate(o.optString("date")) : (day != null ? day : today())};
        final String[] time = {o != null ? o.optString("time", "") : ""};
        final int[] prio = {1};
        if (o != null) {
            String p = o.optString("priority", "Normal");
            for (int i = 0; i < PRIORITIES.length; i++) if (PRIORITIES[i].equals(p)) prio[0] = i;
        }

        LinearLayout c = Ui.vbox();
        LinearLayout g1 = Ui.group();
        EditText title = Ui.field("Título", o != null ? o.optString("title") : "", false);
        EditText desc = Ui.area("Descrição", o != null ? o.optString("desc") : "", 2);
        Ui.addRow(g1, title, 16);
        Ui.addRow(g1, desc, 16);
        c.addView(g1);

        c.addView(Ui.space(20));
        LinearLayout g2 = Ui.group();
        LinearLayout dr = Ui.row("calendar", Ui.RED, "Data", null, prettyDate(date[0]), false, null);
        TextView dv = (TextView) dr.getChildAt(dr.getChildCount() - 1);
        dv.setTextColor(Ui.accent);
        dr.setBackground(Ui.pressable(Ui.CELL, 0));
        dr.setOnClickListener(v -> pickDate(date[0], d -> {
            date[0] = d;
            dv.setText(prettyDate(d));
        }));
        Ui.addRow(g2, dr, 59);
        LinearLayout tr = Ui.row("clock", Ui.BLUE, "Hora", null, time[0].isEmpty() ? "Sem hora" : time[0], false, null);
        TextView tv = (TextView) tr.getChildAt(tr.getChildCount() - 1);
        tv.setTextColor(Ui.accent);
        tr.setBackground(Ui.pressable(Ui.CELL, 0));
        tr.setOnClickListener(v -> pickTime(time[0].isEmpty() ? "09:00" : time[0], t -> {
            time[0] = t;
            tv.setText(t);
        }));
        Ui.addRow(g2, tr, 59);
        LinearLayout pr = Ui.hbox();
        pr.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(10));
        FrameLayout pb = Ui.badge("flag", Ui.ORANGE);
        ((LinearLayout.LayoutParams) pb.getLayoutParams()).rightMargin = Ui.dp(14);
        pr.addView(pb);
        pr.addView(Ui.text("Prioridade", 17, Ui.LABEL), Ui.weight(1));
        pr.addView(Ui.segmented(PRIORITIES, prio[0], i -> prio[0] = i), Ui.lp(Ui.dp(190), -2));
        Ui.addRow(g2, pr, 59);
        c.addView(g2);

        Dialog[] d = new Dialog[1];
        if (o != null) {
            c.addView(Ui.space(20));
            LinearLayout g3 = Ui.group();
            Ui.addRow(g3, Ui.actionRow("Eliminar aviso", Ui.RED, v -> Ui.confirm("Eliminar este aviso?", "Eliminar", () -> {
                all.remove(index);
                store("avisos", all);
                d[0].dismiss();
                refresh();
            })), 0);
            c.addView(g3);
        }
        d[0] = Ui.sheet(o == null ? "Novo aviso" : "Editar aviso", c, o == null ? "Adicionar" : "Guardar", () -> {
            String t = title.getText().toString().trim();
            if (t.isEmpty()) {
                Ui.toast("Indica um título.");
                return;
            }
            try {
                JSONObject n = o != null ? o : new JSONObject();
                n.put("title", t);
                n.put("desc", desc.getText().toString().trim());
                n.put("date", date[0]);
                n.put("time", time[0]);
                n.put("priority", PRIORITIES[prio[0]]);
                if (o == null) {
                    n.put("done", false);
                    all.put(n);
                }
                store("avisos", all);
                d[0].dismiss();
                refresh();
            } catch (Exception e) {
                Ui.toast("Erro ao guardar.");
            }
        });
        d[0].show();
        if (o == null) title.requestFocus();
    }

    private boolean hasNotice(String day) {
        JSONArray a = entries("avisos");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && normalDate(o.optString("date")).equals(day)) return true;
        }
        return false;
    }

    // ======================================================================
    // TRABALHO
    // ======================================================================

    private void workHome() {
        LinearLayout body = page("Trabalho", null, null);

        body.addView(Ui.primary("Iniciar turno", v -> startShiftSheet()));

        try (Cursor s = db.openShifts()) {
            if (s.getCount() > 0) {
                body.addView(Ui.sectionHeader("Em curso"));
                LinearLayout g = Ui.group();
                while (s.moveToNext()) {
                    long id = s.getLong(s.getColumnIndexOrThrow("id"));
                    String name = s.getString(s.getColumnIndexOrThrow("turno"));
                    int open = s.getInt(s.getColumnIndexOrThrow("abertas"));
                    String sub = prettyDate(s.getString(s.getColumnIndexOrThrow("data"))) + " • "
                            + s.getString(s.getColumnIndexOrThrow("inicio")) + "–" + s.getString(s.getColumnIndexOrThrow("fim"));
                    Ui.addRow(g, Ui.row(shiftIcon(name), shiftColor(name), "Turno da " + name, sub,
                            open + (open == 1 ? " obra" : " obras"), true, v -> go(() -> showShift(id))), 59);
                }
                body.addView(g);
            }
        }

        int[] w = totalsFor(weekStart(0), weekEnd(0));
        body.addView(Ui.sectionHeader("Esta semana"));
        LinearLayout tiles = Ui.hbox();
        tiles.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        tiles.addView(tile("Feitas", String.valueOf(w[0]), Ui.accent, "box"), tileLp(0));
        tiles.addView(tile("Defeito", String.valueOf(w[1]), Ui.RED, "close"), tileLp(8));
        tiles.addView(tile("Obras", String.valueOf(w[2]), Ui.BLUE, "check"), tileLp(8));
        body.addView(tiles, Ui.match());

        body.addView(Ui.sectionHeader("Histórico de produção"));
        LinearLayout g = Ui.group();
        Ui.addRow(g, Ui.row("box", Ui.BLUE, "Obras realizadas", null, String.valueOf(countCompleted()), true,
                v -> go(this::completedWorks)), 59);
        Ui.addRow(g, Ui.row("chart", Ui.PURPLE, "Estatísticas", "Semana e mês, com gráfico", null, true,
                v -> go(this::stats)), 59);
        Ui.addRow(g, Ui.row("history", Ui.TEAL, "Todos os turnos", null, null, true, v -> go(this::allShifts)), 59);
        Ui.addRow(g, Ui.row("share", Ui.GREEN, "Exportar para Excel (CSV)", null, null, true, v -> exportCsv()), 59);
        body.addView(g);
    }

    /** Folha para escolher o turno (Manhã / Tarde / Noite / outro horário). */
    private void startShiftSheet() {
        LinearLayout c = Ui.vbox();
        TextView hint = Ui.text("Escolhe o turno que vais iniciar", 15, Ui.GRAY);
        hint.setLayoutParams(Ui.margins(Ui.match(), 32, 4, 32, 10));
        c.addView(hint);
        LinearLayout g = Ui.group();
        Dialog[] d = new Dialog[1];
        int suggested = suggestedShift();
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            String[] se = shiftTimes(i);
            LinearLayout r = Ui.row(SHIFT_ICONS[i], SHIFT_COLORS[i], SHIFT_NAMES[i], se[0] + " – " + se[1],
                    i == suggested ? "Sugerido" : null, true, v -> {
                        d[0].dismiss();
                        configureShiftSheet(SHIFT_NAMES[idx], se[0], se[1]);
                    });
            Ui.addRow(g, r, 59);
        }
        c.addView(g);
        d[0] = Ui.sheet("Iniciar turno", c, null, null);
        d[0].show();
    }

    private int suggestedShift() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h >= 5 && h < 13 ? 0 : h >= 13 && h < 21 ? 1 : 2;
    }

    private void configureShiftSheet(String name, String start, String end) {
        final String[] date = {today()};
        final String[] st = {start}, en = {end};
        LinearLayout c = Ui.vbox();
        LinearLayout g = Ui.group();
        LinearLayout dr = Ui.row("calendar", Ui.RED, "Data", null, prettyDate(date[0]), false, null);
        TextView dv = (TextView) dr.getChildAt(dr.getChildCount() - 1);
        dv.setTextColor(Ui.accent);
        dr.setBackground(Ui.pressable(Ui.CELL, 0));
        dr.setOnClickListener(v -> pickDate(date[0], d -> {
            date[0] = d;
            dv.setText(prettyDate(d));
        }));
        Ui.addRow(g, dr, 59);
        LinearLayout sr = Ui.row("play", Ui.GREEN, "Início", null, st[0], false, null);
        TextView sv = (TextView) sr.getChildAt(sr.getChildCount() - 1);
        sv.setTextColor(Ui.accent);
        sr.setBackground(Ui.pressable(Ui.CELL, 0));
        sr.setOnClickListener(v -> pickTime(st[0], t -> {
            st[0] = t;
            sv.setText(t);
        }));
        Ui.addRow(g, sr, 59);
        LinearLayout er = Ui.row("clock", Ui.ORANGE, "Fim", null, en[0], false, null);
        TextView ev = (TextView) er.getChildAt(er.getChildCount() - 1);
        ev.setTextColor(Ui.accent);
        er.setBackground(Ui.pressable(Ui.CELL, 0));
        er.setOnClickListener(v -> pickTime(en[0], t -> {
            en[0] = t;
            ev.setText(t);
        }));
        Ui.addRow(g, er, 59);
        c.addView(g);
        Dialog[] d = new Dialog[1];
        c.addView(Ui.primary("Começar trabalho", v -> {
            try {
                long id = db.createShift(date[0], name, st[0], en[0]);
                d[0].dismiss();
                tab = 2;
                stack.clear();
                current = this::workHome;
                go(() -> showShift(id));
                newWorkSheet(id);
            } catch (Exception e) {
                Ui.toast("Erro: " + e.getMessage());
            }
        }));
        d[0] = Ui.sheet("Turno da " + name, c, null, null);
        d[0].show();
    }

    private void showShift(long id) {
        String name, date, start, end;
        try (Cursor s = db.shift(id)) {
            if (!s.moveToFirst()) {
                back();
                return;
            }
            name = s.getString(s.getColumnIndexOrThrow("turno"));
            date = s.getString(s.getColumnIndexOrThrow("data"));
            start = s.getString(s.getColumnIndexOrThrow("inicio"));
            end = s.getString(s.getColumnIndexOrThrow("fim"));
        }
        LinearLayout body = page("Turno da " + name, "Trabalho",
                Ui.circleButton("plus", Ui.accent, v -> newWorkSheet(id)));
        TextView sub = Ui.medium(prettyDate(date) + " • " + start + "–" + end, 15, Ui.GRAY);
        sub.setLayoutParams(Ui.margins(Ui.match(), 16, 0, 16, 10));
        body.addView(sub, 1);

        List<long[]> openIds = new ArrayList<>();
        int made = 0, bad = 0, doneCount = 0;
        LinearLayout openG = Ui.group(), doneG = Ui.group();
        try (Cursor w = db.works(id)) {
            while (w.moveToNext()) {
                long wid = w.getLong(w.getColumnIndexOrThrow("id"));
                String ref = w.getString(w.getColumnIndexOrThrow("referencia"));
                String cli = w.getString(w.getColumnIndexOrThrow("cliente"));
                int st = w.getInt(w.getColumnIndexOrThrow("estado"));
                int b = w.getInt(w.getColumnIndexOrThrow("boas"));
                int d = w.getInt(w.getColumnIndexOrThrow("defeituosas"));
                String obs = w.getString(w.getColumnIndexOrThrow("observacoes"));
                if (st == 0) {
                    openIds.add(new long[]{wid});
                    Ui.addRow(openG, Ui.row("box", Ui.ORANGE, "Obra " + ref,
                            cli.isEmpty() ? "Sem cliente" : cli, "Terminar", true,
                            v -> Ui.actionSheet("Obra " + ref, new String[]{"Terminar obra", "Editar", "Eliminar"},
                                    new int[]{Ui.accent == Ui.ACCENTS[0] ? Ui.GREEN : Ui.accent, Ui.BLUE, Ui.RED}, i -> {
                                        if (i == 0) finishWorkSheet(wid, ref);
                                        else if (i == 1) editWorkSheet(wid);
                                        else confirmDeleteWork(wid);
                                    })), 59);
                } else {
                    made += b;
                    bad += d;
                    doneCount++;
                    String s2 = (cli.isEmpty() ? "" : cli) + (obs.isEmpty() ? "" : (cli.isEmpty() ? "" : " • ") + obs);
                    Ui.addRow(doneG, Ui.row("check", Ui.GREEN, "Obra " + ref, s2.isEmpty() ? null : s2,
                            b + (d > 0 ? "  ·  " + d + "✕" : ""), true,
                            v -> Ui.actionSheet("Obra " + ref, new String[]{"Editar", "Reabrir obra", "Eliminar"},
                                    new int[]{Ui.BLUE, Ui.ORANGE, Ui.RED}, i -> {
                                        if (i == 0) editWorkSheet(wid);
                                        else if (i == 1) {
                                            db.reopenWork(wid);
                                            refresh();
                                        } else confirmDeleteWork(wid);
                                    })), 59);
                }
            }
        }

        LinearLayout tiles = Ui.hbox();
        tiles.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        tiles.addView(tile("Feitas", String.valueOf(made), Ui.accent, "box"), tileLp(0));
        tiles.addView(tile("Defeito", String.valueOf(bad), Ui.RED, "close"), tileLp(8));
        tiles.addView(tile("Concluídas", String.valueOf(doneCount), Ui.BLUE, "check"), tileLp(8));
        body.addView(tiles, Ui.match());

        body.addView(Ui.sectionHeader("Obras em curso"));
        if (openG.getChildCount() == 0) {
            Ui.addRow(openG, Ui.row(null, 0, "Sem obras em curso", null, null, false, null), 16);
            ((TextView) ((LinearLayout) ((LinearLayout) openG.getChildAt(0)).getChildAt(0)).getChildAt(0)).setTextColor(Ui.GRAY);
        }
        Ui.addRow(openG, Ui.row("plus", Ui.accent, "Nova obra", null, null, false, v -> newWorkSheet(id)), 59);
        body.addView(openG);

        if (doneG.getChildCount() > 0) {
            body.addView(Ui.sectionHeader("Concluídas"));
            body.addView(doneG);
        }

        body.addView(Ui.space(26));
        LinearLayout dg = Ui.group();
        Ui.addRow(dg, Ui.actionRow("Eliminar turno", Ui.RED, v ->
                Ui.confirm("O turno e todas as suas obras serão eliminados. Esta ação não pode ser anulada.",
                        "Eliminar turno", () -> {
                            db.deleteShift(id);
                            back();
                        })), 0);
        body.addView(dg);
    }

    private void newWorkSheet(long shiftId) {
        LinearLayout c = Ui.vbox();
        LinearLayout g = Ui.group();
        EditText ref = Ui.field("Número da obra", "", false);
        EditText cli = Ui.field("Cliente", "", false);
        Ui.addRow(g, ref, 16);
        Ui.addRow(g, cli, 16);
        c.addView(g);

        // Clientes recentes como atalhos
        List<String> recent = recentClients();
        if (!recent.isEmpty()) {
            c.addView(Ui.sectionHeader("Clientes recentes"));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = Ui.hbox();
            chips.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
            for (String r : recent) {
                TextView chip = Ui.pill(r, Ui.CELL2, Ui.LABEL, v -> {
                    cli.setText(r);
                    cli.setSelection(r.length());
                });
                LinearLayout.LayoutParams p = Ui.lp(-2, -2);
                p.rightMargin = Ui.dp(8);
                chips.addView(chip, p);
            }
            hs.addView(chips);
            c.addView(hs);
        }
        Dialog[] d = new Dialog[1];
        d[0] = Ui.sheet("Nova obra", c, "Adicionar", () -> {
            String r = ref.getText().toString().trim(), cl = cli.getText().toString().trim();
            if (r.isEmpty() || cl.isEmpty()) {
                Ui.toast("Preenche o número da obra e o cliente.");
                return;
            }
            db.addWork(shiftId, r, cl);
            d[0].dismiss();
            refresh();
        });
        d[0].show();
        ref.requestFocus();
    }

    private List<String> recentClients() {
        List<String> out = new ArrayList<>();
        try (Cursor c = db.getReadableDatabase().rawQuery(
                "SELECT cliente FROM referencias WHERE cliente<>'' GROUP BY cliente ORDER BY MAX(id) DESC LIMIT 8", null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    /** Linha com campo numérico e botões − / + . */
    private LinearLayout stepper(String label, EditText field) {
        LinearLayout r = Ui.hbox();
        r.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(10), Ui.dp(8));
        r.addView(Ui.text(label, 17, Ui.LABEL), Ui.weight(1));
        LinearLayout box = Ui.hbox();
        box.setBackground(Ui.round(Ui.CELL2, 9));
        FrameLayout minus = stepBtn("minus", () -> field.setText(String.valueOf(Math.max(0, num(field) - 1))));
        FrameLayout plus = stepBtn("plus", () -> field.setText(String.valueOf(num(field) + 1)));
        field.setGravity(Gravity.CENTER);
        field.setPadding(Ui.dp(4), Ui.dp(6), Ui.dp(4), Ui.dp(6));
        field.setSelectAllOnFocus(true);
        box.addView(minus);
        box.addView(field, Ui.lp(Ui.dp(76), -2));
        box.addView(plus);
        r.addView(box);
        return r;
    }

    private FrameLayout stepBtn(String icon, Runnable r) {
        FrameLayout f = new FrameLayout(this);
        f.addView(Ui.icon(icon, Ui.LABEL, 16), new FrameLayout.LayoutParams(Ui.dp(16), Ui.dp(16), Gravity.CENTER));
        f.setLayoutParams(Ui.lp(Ui.dp(42), Ui.dp(36)));
        f.setOnClickListener(v -> {
            Ui.haptic(v);
            r.run();
        });
        return f;
    }

    private static int num(EditText e) {
        try {
            return Integer.parseInt(e.getText().toString().trim());
        } catch (Exception ex) {
            return 0;
        }
    }

    private void finishWorkSheet(long workId, String ref) {
        LinearLayout c = Ui.vbox();
        LinearLayout g = Ui.group();
        EditText made = Ui.field("0", "", true);
        EditText bad = Ui.field("0", "", true);
        Ui.addRow(g, stepper("Peças feitas", made), 16);
        Ui.addRow(g, stepper("Com defeito", bad), 16);
        c.addView(g);
        TextView rate = Ui.sectionFooter("");
        c.addView(rate);
        TextWatcher tw = new SimpleWatcher(() -> {
            int m = num(made), b = num(bad);
            rate.setText(m > 0 ? String.format(PT, "Taxa de defeitos: %.1f%%  •  Boas: %d", 100.0 * b / m, Math.max(0, m - b)) : "");
            rate.setTextColor(b > m ? Ui.RED : Ui.GRAY);
        });
        made.addTextChangedListener(tw);
        bad.addTextChangedListener(tw);
        c.addView(Ui.space(14));
        LinearLayout g2 = Ui.group();
        EditText obs = Ui.area("Observações (opcional)", "", 2);
        Ui.addRow(g2, obs, 16);
        c.addView(g2);
        Dialog[] d = new Dialog[1];
        d[0] = Ui.sheet("Terminar obra " + ref, c, "Guardar", () -> {
            if (made.getText().toString().trim().isEmpty()) {
                Ui.toast("Indica as peças feitas.");
                return;
            }
            int m = num(made), b = num(bad);
            if (b > m) {
                Ui.toast("As defeituosas não podem exceder as peças feitas.");
                return;
            }
            db.finish(workId, m, b, obs.getText().toString().trim());
            d[0].dismiss();
            refresh();
        });
        d[0].show();
        made.requestFocus();
    }

    private void editWorkSheet(long workId) {
        String ref, cli, obs;
        int b, df, st;
        try (Cursor w = db.work(workId)) {
            if (!w.moveToFirst()) return;
            ref = w.getString(w.getColumnIndexOrThrow("referencia"));
            cli = w.getString(w.getColumnIndexOrThrow("cliente"));
            obs = w.getString(w.getColumnIndexOrThrow("observacoes"));
            b = w.getInt(w.getColumnIndexOrThrow("boas"));
            df = w.getInt(w.getColumnIndexOrThrow("defeituosas"));
            st = w.getInt(w.getColumnIndexOrThrow("estado"));
        }
        LinearLayout c = Ui.vbox();
        LinearLayout g = Ui.group();
        EditText fr = Ui.field("Número da obra", ref, false);
        EditText fc = Ui.field("Cliente", cli, false);
        Ui.addRow(g, fr, 16);
        Ui.addRow(g, fc, 16);
        c.addView(g);
        EditText fm = Ui.field("0", String.valueOf(b), true);
        EditText fb = Ui.field("0", String.valueOf(df), true);
        if (st == 1) {
            c.addView(Ui.space(20));
            LinearLayout g2 = Ui.group();
            Ui.addRow(g2, stepper("Peças feitas", fm), 16);
            Ui.addRow(g2, stepper("Com defeito", fb), 16);
            c.addView(g2);
        }
        c.addView(Ui.space(20));
        LinearLayout g3 = Ui.group();
        EditText fo = Ui.area("Observações", obs, 2);
        Ui.addRow(g3, fo, 16);
        c.addView(g3);
        Dialog[] d = new Dialog[1];
        d[0] = Ui.sheet("Editar obra", c, "Guardar", () -> {
            String r = fr.getText().toString().trim();
            if (r.isEmpty()) {
                Ui.toast("Indica o número da obra.");
                return;
            }
            int m = num(fm), x = num(fb);
            if (x > m) {
                Ui.toast("As defeituosas não podem exceder as peças feitas.");
                return;
            }
            db.updateWork(workId, r, fc.getText().toString().trim(), m, x, fo.getText().toString().trim());
            d[0].dismiss();
            refresh();
        });
        d[0].show();
    }

    private void confirmDeleteWork(long id) {
        Ui.confirm("Eliminar obra? Esta ação não pode ser anulada.", "Eliminar obra", () -> {
            db.deleteWork(id);
            refresh();
        });
    }

    private int countCompleted() {
        try (Cursor c = db.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM referencias WHERE estado=1", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private void completedWorks() {
        LinearLayout body = page("Obras realizadas", "Trabalho", Ui.circleButton("share", Ui.accent, v -> exportCsv()));
        EditText[] q = new EditText[1];
        body.addView(Ui.searchBar(q, "Procurar obra, cliente ou nota"));
        q[0].setText(workFilter);
        LinearLayout list = Ui.vbox();
        body.addView(list, Ui.match());
        Runnable fill = () -> {
            list.removeAllViews();
            String lastDay = null;
            LinearLayout g = null;
            int n = 0;
            try (Cursor c = db.completed(workFilter)) {
                while (c.moveToNext()) {
                    String day = normalDate(c.getString(c.getColumnIndexOrThrow("data")));
                    if (!day.equals(lastDay)) {
                        list.addView(Ui.sectionHeader(cap(fmt(parseIso(day), "EEEE, d MMM yyyy"))));
                        g = Ui.group();
                        list.addView(g);
                        lastDay = day;
                    }
                    long wid = c.getLong(c.getColumnIndexOrThrow("id"));
                    String ref = c.getString(c.getColumnIndexOrThrow("referencia"));
                    String cli = c.getString(c.getColumnIndexOrThrow("cliente"));
                    String obs = c.getString(c.getColumnIndexOrThrow("observacoes"));
                    String turno = c.getString(c.getColumnIndexOrThrow("turno"));
                    int b = c.getInt(c.getColumnIndexOrThrow("boas"));
                    int d = c.getInt(c.getColumnIndexOrThrow("defeituosas"));
                    String sub = (cli.isEmpty() ? "" : cli + " • ") + turno + (obs.isEmpty() ? "" : " • " + obs);
                    LinearLayout row = Ui.row(null, 0, "Obra " + ref, sub, null, false, v ->
                            Ui.actionSheet("Obra " + ref, new String[]{"Editar", "Reabrir obra", "Eliminar"},
                                    new int[]{Ui.BLUE, Ui.ORANGE, Ui.RED}, i -> {
                                        if (i == 0) editWorkSheet(wid);
                                        else if (i == 1) {
                                            db.reopenWork(wid);
                                            refresh();
                                        } else confirmDeleteWork(wid);
                                    }));
                    LinearLayout nums = Ui.vbox();
                    nums.setGravity(Gravity.END);
                    nums.addView(Ui.bold(String.valueOf(b), 17, Ui.LABEL));
                    if (d > 0) nums.addView(Ui.text(d + " defeito", 13, Ui.RED));
                    row.addView(nums);
                    Ui.addRow(g, row, 16);
                    n++;
                }
            }
            if (n == 0) list.addView(empty("box", workFilter.isEmpty() ? "Ainda sem obras concluídas" : "Sem resultados",
                    workFilter.isEmpty() ? "As obras terminadas aparecem aqui." : "Tenta outro termo de pesquisa."));
        };
        fill.run();
        q[0].addTextChangedListener(new SimpleWatcher(() -> {
            workFilter = q[0].getText().toString();
            fill.run();
        }));
    }

    private void allShifts() {
        LinearLayout body = page("Todos os turnos", "Trabalho", null);
        String lastMonth = null;
        LinearLayout g = null;
        int n = 0;
        try (Cursor s = db.shifts()) {
            while (s.moveToNext()) {
                String day = normalDate(s.getString(s.getColumnIndexOrThrow("data")));
                String m = cap(fmt(parseIso(day), "MMMM yyyy"));
                if (!m.equals(lastMonth)) {
                    body.addView(Ui.sectionHeader(m));
                    g = Ui.group();
                    body.addView(g);
                    lastMonth = m;
                }
                long id = s.getLong(s.getColumnIndexOrThrow("id"));
                String name = s.getString(s.getColumnIndexOrThrow("turno"));
                int made = s.getInt(s.getColumnIndexOrThrow("boas"));
                int open = s.getInt(s.getColumnIndexOrThrow("abertas"));
                int done = s.getInt(s.getColumnIndexOrThrow("concluidas"));
                String sub = prettyDate(day) + " • " + done + (done == 1 ? " obra" : " obras")
                        + (open > 0 ? " • " + open + " em curso" : "");
                Ui.addRow(g, Ui.row(shiftIcon(name), shiftColor(name), "Turno da " + name, sub,
                        made + " pç", true, v -> go(() -> showShift(id))), 59);
                n++;
            }
        }
        if (n == 0) body.addView(empty("history", "Sem turnos", "Inicia um turno para começares a registar produção."));
    }

    // ======================================================================
    // ESTATÍSTICAS
    // ======================================================================

    private void stats() {
        LinearLayout body = page("Estatísticas", tab == 2 ? "Trabalho" : "Início", null);
        LinearLayout segWrap = Ui.vbox();
        segWrap.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(12));
        segWrap.addView(Ui.segmented(new String[]{"Semana", "Mês"}, statsMode, i -> {
            statsMode = i;
            statsOffset = 0;
            refresh();
        }), Ui.match());
        body.addView(segWrap);

        String from, to;
        String[] labels;
        Calendar c = Calendar.getInstance();
        if (statsMode == 0) {
            from = weekStart(statsOffset);
            to = weekEnd(statsOffset);
            labels = new String[]{"S", "T", "Q", "Q", "S", "S", "D"};
        } else {
            c.add(Calendar.MONTH, statsOffset);
            c.set(Calendar.DAY_OF_MONTH, 1);
            from = iso(c.getTime());
            int days = c.getActualMaximum(Calendar.DAY_OF_MONTH);
            c.set(Calendar.DAY_OF_MONTH, days);
            to = iso(c.getTime());
            labels = new String[days];
            for (int i = 0; i < days; i++) labels[i] = String.valueOf(i + 1);
        }

        // Navegação do período
        LinearLayout nav = Ui.hbox();
        nav.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(10));
        nav.addView(Ui.circleButton("back", Ui.accent, v -> {
            statsOffset--;
            refresh();
        }));
        String period = statsMode == 0
                ? fmt(parseIso(from), "d MMM") + " – " + fmt(parseIso(to), "d MMM yyyy")
                : cap(fmt(parseIso(from), "MMMM yyyy"));
        TextView pl = Ui.bold(period, 17, Ui.LABEL);
        pl.setGravity(Gravity.CENTER);
        nav.addView(pl, Ui.weight(1));
        FrameLayout nx = Ui.circleButton("chevron", statsOffset < 0 ? Ui.accent : Ui.LABEL3, v -> {
            if (statsOffset < 0) {
                statsOffset++;
                refresh();
            }
        });
        nav.addView(nx);
        body.addView(nav);

        // Dados por dia
        int n = labels.length;
        int[] made = new int[n], bad = new int[n];
        int works = 0;
        try (Cursor cur = db.completed("")) {
            while (cur.moveToNext()) {
                String d = normalDate(cur.getString(cur.getColumnIndexOrThrow("data")));
                if (d.compareTo(from) < 0 || d.compareTo(to) > 0) continue;
                int idx = (int) Math.round((parseIso(d).getTime() - parseIso(from).getTime()) / 86400000.0);
                if (idx < 0 || idx >= n) continue;
                made[idx] += cur.getInt(cur.getColumnIndexOrThrow("boas"));
                bad[idx] += cur.getInt(cur.getColumnIndexOrThrow("defeituosas"));
                works++;
            }
        }
        int totMade = 0, totBad = 0, best = -1;
        for (int i = 0; i < n; i++) {
            totMade += made[i];
            totBad += bad[i];
            if (made[i] > 0 && (best < 0 || made[i] > made[best])) best = i;
        }
        int hi = -1;
        if (statsOffset == 0) {
            String td = today();
            int idx = (int) Math.round((parseIso(td).getTime() - parseIso(from).getTime()) / 86400000.0);
            if (idx >= 0 && idx < n) hi = idx;
        }

        LinearLayout card = Ui.vbox();
        card.setBackground(Ui.round(Ui.CELL, 16));
        card.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(12), Ui.dp(10));
        card.addView(Ui.medium("TOTAL DE PEÇAS FEITAS", 12, Ui.GRAY));
        LinearLayout big = Ui.hbox();
        big.setGravity(Gravity.BOTTOM);
        big.addView(Ui.bold(String.valueOf(totMade), 34, Ui.LABEL));
        TextView unit = Ui.medium(" peças", 15, Ui.GRAY);
        unit.setPadding(0, 0, 0, Ui.dp(4));
        big.addView(unit);
        card.addView(big);
        card.addView(new BarChart(this, made, bad, labels, hi), Ui.margins(Ui.lp(-1, Ui.dp(200)), 0, 8, 0, 0));
        LinearLayout legend = Ui.hbox();
        legend.setPadding(0, Ui.dp(6), 0, 0);
        legend.addView(legendDot(Ui.accent, "Peças feitas"));
        View sp = new View(this);
        legend.addView(sp, Ui.lp(Ui.dp(16), 1));
        legend.addView(legendDot(Ui.RED, "Com defeito"));
        card.addView(legend);
        body.addView(card, Ui.margins(Ui.match(), 16, 0, 16, 0));

        body.addView(Ui.sectionHeader("Resumo"));
        LinearLayout g = Ui.group();
        Ui.addRow(g, Ui.row("check", Ui.GREEN, "Peças boas", null, String.valueOf(Math.max(0, totMade - totBad)), false, null), 59);
        Ui.addRow(g, Ui.row("close", Ui.RED, "Peças defeituosas", null, String.valueOf(totBad), false, null), 59);
        Ui.addRow(g, Ui.row("flag", Ui.ORANGE, "Taxa de defeitos", null,
                totMade > 0 ? String.format(PT, "%.2f%%", 100.0 * totBad / totMade) : "—", false, null), 59);
        Ui.addRow(g, Ui.row("box", Ui.BLUE, "Obras concluídas", null, String.valueOf(works), false, null), 59);
        int activeDays = 0;
        for (int v : made) if (v > 0) activeDays++;
        Ui.addRow(g, Ui.row("chart", Ui.PURPLE, "Média por dia trabalhado", null,
                activeDays > 0 ? String.valueOf(Math.round(totMade / (float) activeDays)) : "—", false, null), 59);
        if (best >= 0) {
            Calendar bc = Calendar.getInstance();
            bc.setTime(parseIso(from));
            bc.add(Calendar.DAY_OF_MONTH, best);
            Ui.addRow(g, Ui.row("sun", Ui.YELLOW, "Melhor dia", cap(fmt(bc.getTime(), "EEEE, d MMM")),
                    made[best] + " pç", false, null), 59);
        }
        body.addView(g);
    }

    private View legendDot(int color, String label) {
        LinearLayout l = Ui.hbox();
        View d = new View(this);
        d.setBackground(Ui.round(color, 3));
        l.addView(d, Ui.lp(Ui.dp(10), Ui.dp(10)));
        TextView t = Ui.text(label, 13, Ui.GRAY);
        t.setPadding(Ui.dp(6), 0, 0, 0);
        l.addView(t);
        return l;
    }

    /** {feitas, defeituosas, obras} entre duas datas (inclusive). */
    private int[] totalsFor(String from, String to) {
        int[] r = new int[3];
        try (Cursor c = db.completed("")) {
            while (c.moveToNext()) {
                String d = normalDate(c.getString(c.getColumnIndexOrThrow("data")));
                if (d.compareTo(from) < 0 || d.compareTo(to) > 0) continue;
                r[0] += c.getInt(c.getColumnIndexOrThrow("boas"));
                r[1] += c.getInt(c.getColumnIndexOrThrow("defeituosas"));
                r[2]++;
            }
        }
        return r;
    }

    // ======================================================================
    // NOTAS
    // ======================================================================

    private void notes() {
        LinearLayout body = page("Notas", null, Ui.circleButton("edit", Ui.accent, v -> go(() -> noteEditor(-1))));
        EditText[] q = new EditText[1];
        body.addView(Ui.searchBar(q, "Procurar"));
        q[0].setText(noteFilter);
        LinearLayout list = Ui.vbox();
        body.addView(list, Ui.match());
        Runnable fill = () -> {
            list.removeAllViews();
            JSONArray all = entries("notas");
            String f = noteFilter.trim().toLowerCase(PT);
            LinearLayout g = Ui.group();
            int n = 0;
            for (int i = all.length() - 1; i >= 0; i--) {
                JSONObject o = all.optJSONObject(i);
                if (o == null) continue;
                String title = o.optString("title"), desc = o.optString("desc");
                if (!f.isEmpty() && !(title + " " + desc).toLowerCase(PT).contains(f)) continue;
                final int idx = i;
                List<String> ph = photosOf(o);
                LinearLayout r = Ui.hbox();
                r.setPadding(Ui.dp(16), Ui.dp(11), Ui.dp(14), Ui.dp(11));
                r.setBackground(Ui.pressable(Ui.CELL, 0));
                LinearLayout tx = Ui.vbox();
                TextView t = Ui.bold(title.isEmpty() ? "Nota sem título" : title, 17, Ui.LABEL);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tx.addView(t);
                String first = desc.replace('\n', ' ').trim();
                String date = o.optString("date");
                TextView s = Ui.text((date.isEmpty() ? "" : prettyDate(normalDate(date)) + "   ")
                        + (first.isEmpty() ? "Sem texto adicional" : first), 15, Ui.LABEL2);
                s.setSingleLine(true);
                s.setEllipsize(android.text.TextUtils.TruncateAt.END);
                s.setPadding(0, Ui.dp(4), 0, 0);
                tx.addView(s);
                if (!ph.isEmpty()) {
                    LinearLayout pi = Ui.hbox();
                    pi.setPadding(0, Ui.dp(5), 0, 0);
                    pi.addView(Ui.icon("photo", Ui.GRAY, 13));
                    TextView pc = Ui.text(" " + ph.size() + (ph.size() == 1 ? " fotografia" : " fotografias"), 13, Ui.GRAY);
                    pi.addView(pc);
                    tx.addView(pi);
                }
                r.addView(tx, Ui.weight(1));
                if (!ph.isEmpty()) {
                    ImageView iv = thumb(ph.get(0), 52);
                    if (iv != null) {
                        LinearLayout.LayoutParams p = Ui.lp(Ui.dp(52), Ui.dp(52));
                        p.leftMargin = Ui.dp(12);
                        r.addView(iv, p);
                    }
                }
                r.setOnClickListener(v -> {
                    Ui.haptic(v);
                    go(() -> noteEditor(idx));
                });
                Ui.addRow(g, r, 16);
                n++;
            }
            if (n > 0) {
                list.addView(Ui.space(10));
                list.addView(g);
                TextView cnt = Ui.sectionFooter(n + (n == 1 ? " nota" : " notas"));
                cnt.setGravity(Gravity.CENTER);
                list.addView(cnt);
            } else {
                list.addView(empty("note", f.isEmpty() ? "Ainda sem notas" : "Sem resultados",
                        f.isEmpty() ? "Toca no lápis para escrever a primeira nota." : "Tenta outro termo de pesquisa."));
            }
        };
        fill.run();
        q[0].addTextChangedListener(new SimpleWatcher(() -> {
            noteFilter = q[0].getText().toString();
            fill.run();
        }));
    }

    private void noteEditor(int index) {
        JSONArray all = entries("notas");
        JSONObject o = index >= 0 ? all.optJSONObject(index) : null;
        notePhotos.clear();
        if (o != null) notePhotos.addAll(photosOf(o));

        LinearLayout right = Ui.hbox();
        right.addView(Ui.circleButton("camera", Ui.accent, v -> takePhoto(this::refreshNotePhotos)));
        View gap = new View(this);
        right.addView(gap, Ui.lp(Ui.dp(10), 1));
        right.addView(Ui.circleButton("share", Ui.accent, v -> shareNote()));
        if (o != null) {
            View gap2 = new View(this);
            right.addView(gap2, Ui.lp(Ui.dp(10), 1));
            right.addView(Ui.circleButton("trash", Ui.RED, v -> Ui.confirm("Eliminar esta nota?", "Eliminar nota", () -> {
                JSONArray a = entries("notas");
                a.remove(index);
                store("notas", a);
                onLeave = null;
                back();
            })));
        }
        LinearLayout body = page("", "Notas", right);
        body.removeViewAt(0); // sem título grande: o título é editável

        String created = o != null ? o.optString("date") : "";
        TextView when = Ui.text(created.isEmpty() ? cap(fmt(new Date(), "d 'de' MMMM 'de' yyyy")) :
                cap(fmt(parseIso(normalDate(created)), "d 'de' MMMM 'de' yyyy")), 13, Ui.GRAY);
        when.setGravity(Gravity.CENTER);
        when.setPadding(0, Ui.dp(4), 0, Ui.dp(10));
        body.addView(when, Ui.match());

        EditText title = Ui.field("Título", o != null ? o.optString("title") : "", false);
        title.setTextSize(28);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
        title.setSingleLine(false);
        title.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(4));
        body.addView(title, Ui.match());
        EditText text = Ui.area("Escreve aqui os teus apontamentos...", o != null ? o.optString("desc") : "", 8);
        text.setLineSpacing(Ui.dp(4), 1f);
        body.addView(text, Ui.match());

        LinearLayout photos = Ui.vbox();
        photos.setTag("photos");
        body.addView(photos, Ui.match());
        notePhotosPanel = photos;
        refreshNotePhotos();

        final String origT = title.getText().toString(), origD = text.getText().toString();
        final List<String> origP = new ArrayList<>(notePhotos);
        noteShare = () -> new String[]{title.getText().toString(), text.getText().toString()};
        onLeave = () -> {
            String t = title.getText().toString().trim(), d = text.getText().toString().trim();
            boolean changed = !t.equals(origT.trim()) || !d.equals(origD.trim()) || !origP.equals(notePhotos);
            if (!changed) return;
            if (t.isEmpty() && d.isEmpty() && notePhotos.isEmpty()) return;
            if (t.isEmpty()) {
                String first = d.isEmpty() ? "Nota com fotografia" : d.split("\n")[0];
                t = first.length() > 40 ? first.substring(0, 40) + "…" : first;
            }
            try {
                JSONArray a = entries("notas");
                JSONObject n = (index >= 0 && index < a.length()) ? a.getJSONObject(index) : new JSONObject();
                n.put("title", t);
                n.put("desc", d);
                n.put("photos", new JSONArray(notePhotos));
                n.put("date", today());
                if (index < 0) a.put(n);
                store("notas", a);
            } catch (Exception e) {
                Ui.toast("Erro ao guardar.");
            }
        };
        if (o == null) title.requestFocus();
    }

    private LinearLayout notePhotosPanel;
    private java.util.function.Supplier<String[]> noteShare;

    private void refreshNotePhotos() {
        LinearLayout p = notePhotosPanel;
        if (p == null) return;
        p.removeAllViews();
        if (notePhotos.isEmpty()) return;
        p.addView(Ui.sectionHeader("Fotografias"));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.hbox();
        row.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        for (String name : new ArrayList<>(notePhotos)) {
            ImageView iv = thumb(name, 120);
            if (iv == null) continue;
            iv.setOnClickListener(v -> showPhoto(name));
            iv.setOnLongClickListener(v -> {
                Ui.confirm("Remover esta fotografia da nota?", "Remover fotografia", () -> {
                    notePhotos.remove(name);
                    refreshNotePhotos();
                });
                return true;
            });
            LinearLayout.LayoutParams lp = Ui.lp(Ui.dp(120), Ui.dp(120));
            lp.rightMargin = Ui.dp(10);
            row.addView(iv, lp);
        }
        hs.addView(row);
        p.addView(hs);
        p.addView(Ui.sectionFooter("Toca para ampliar • mantém premido para remover"));
    }

    private void shareNote() {
        if (noteShare == null) return;
        String[] td = noteShare.get();
        Intent i = new Intent(notePhotos.isEmpty() ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        i.putExtra(Intent.EXTRA_SUBJECT, td[0]);
        i.putExtra(Intent.EXTRA_TEXT, (td[0] + "\n\n" + td[1]).trim());
        if (notePhotos.isEmpty()) {
            i.setType("text/plain");
        } else {
            i.setType("image/jpeg");
            ArrayList<Uri> uris = new ArrayList<>();
            for (String p : notePhotos) uris.add(PhotoProvider.uriFor(p));
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        startActivity(Intent.createChooser(i, "Partilhar nota"));
    }

    private List<String> photosOf(JSONObject o) {
        List<String> out = new ArrayList<>();
        JSONArray a = o.optJSONArray("photos");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                String s = a.optString(i);
                if (!s.isEmpty()) out.add(s);
            }
        } else {
            String s = o.optString("photos", "");
            if (!s.isEmpty()) for (String p : s.split("[,;]")) if (!p.trim().isEmpty()) out.add(p.trim());
        }
        return out;
    }

    private ImageView thumb(String name, int sizeDp) {
        File f = new File(getFilesDir(), name);
        if (!f.exists()) return null;
        BitmapFactory.Options b = new BitmapFactory.Options();
        b.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), b);
        int target = Ui.dp(sizeDp) * 2, sample = 1;
        while (b.outWidth / (sample * 2) >= target && b.outHeight / (sample * 2) >= target) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (bm == null) return null;
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bm);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Ui.round(Ui.CELL2, 10));
        iv.setClipToOutline(true);
        return iv;
    }

    private void showPhoto(String name) {
        Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(Color.BLACK);
        ImageView iv = new ImageView(this);
        Bitmap bm = BitmapFactory.decodeFile(new File(getFilesDir(), name).getAbsolutePath());
        iv.setImageBitmap(bm);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout close = Ui.circleButton("close", Ui.LABEL, v -> d.dismiss());
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(Ui.dp(34), Ui.dp(34), Gravity.TOP | Gravity.END);
        cp.setMargins(0, Ui.dp(16) + insetTop, Ui.dp(16), 0);
        f.addView(close, cp);
        f.setOnClickListener(v -> d.dismiss());
        d.setContentView(f);
        d.show();
    }

    // ======================================================================
    // Câmara
    // ======================================================================

    private void takePhoto(Runnable after) {
        pendingPhoto = "foto_" + System.currentTimeMillis() + ".jpg";
        afterPhoto = after;
        Uri uri = PhotoProvider.uriFor(pendingPhoto);
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
        i.setClipData(ClipData.newRawUri("foto", uri));
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(i, REQ_PHOTO);
        } catch (Exception e) {
            Ui.toast("Câmara indisponível.");
        }
    }

    /** Reduz a fotografia para no máximo 1600 px e corrige a orientação. */
    private void shrinkPhoto(File f) {
        try {
            BitmapFactory.Options b = new BitmapFactory.Options();
            b.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), b);
            int sample = 1;
            while (Math.max(b.outWidth, b.outHeight) / (sample * 2) >= 1600) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (bm == null) return;
            int rot = 0;
            int ori = new ExifInterface(f.getAbsolutePath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            if (ori == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
            else if (ori == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
            else if (ori == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
            float scale = Math.min(1f, 1600f / Math.max(bm.getWidth(), bm.getHeight()));
            Matrix m = new Matrix();
            m.postScale(scale, scale);
            m.postRotate(rot);
            Bitmap out = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
            try (FileOutputStream fo = new FileOutputStream(f)) {
                out.compress(Bitmap.CompressFormat.JPEG, 85, fo);
            }
        } catch (Exception ignored) {
        }
    }

    // ======================================================================
    // Resultados (câmara, CSV, cópias de segurança)
    // ======================================================================

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PHOTO) {
            if (pendingPhoto == null) return;
            File f = new File(getFilesDir(), pendingPhoto);
            if (res == RESULT_OK && f.exists() && f.length() > 0) {
                shrinkPhoto(f);
                notePhotos.add(pendingPhoto);
            } else if (res == RESULT_OK && data != null && data.getExtras() != null
                    && data.getExtras().get("data") instanceof Bitmap) {
                // Câmaras que ignoram EXTRA_OUTPUT devolvem só uma miniatura
                try (FileOutputStream fo = openFileOutput(pendingPhoto, MODE_PRIVATE)) {
                    ((Bitmap) data.getExtras().get("data")).compress(Bitmap.CompressFormat.JPEG, 95, fo);
                    notePhotos.add(pendingPhoto);
                } catch (Exception e) {
                    Ui.toast("Erro ao guardar fotografia.");
                }
            } else if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            pendingPhoto = null;
            if (afterPhoto != null) afterPhoto.run();
            return;
        }
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_CSV) writeCsv(uri);
        else if (req == REQ_BACKUP) writeBackup(uri);
        else if (req == REQ_RESTORE) readBackup(uri);
    }

    private void exportCsv() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE, "producao_" + today() + ".csv");
        startActivityForResult(i, REQ_CSV);
    }

    private static String csv(String s) {
        if (s == null) return "";
        s = s.replace("\r", " ").replace("\n", " ");
        return (s.contains(";") || s.contains("\"")) ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    private void writeCsv(Uri uri) {
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            StringBuilder sb = new StringBuilder("\ufeffData;Turno;Início;Fim;Obra;Cliente;Peças feitas;Peças com defeito;Observações;Estado\r\n");
            try (Cursor c = db.exportRows()) {
                while (c.moveToNext()) {
                    sb.append(csv(normalDate(c.getString(0)))).append(';')
                            .append(csv(c.getString(1))).append(';')
                            .append(csv(c.getString(2))).append(';')
                            .append(csv(c.getString(3))).append(';');
                    if (c.isNull(4)) {
                        sb.append(";;;;;");
                    } else {
                        boolean done = c.getInt(9) == 1;
                        sb.append(csv(c.getString(4))).append(';')
                                .append(csv(c.getString(5))).append(';')
                                .append(done ? c.getInt(6) : "").append(';')
                                .append(done ? c.getInt(7) : "").append(';')
                                .append(csv(c.getString(8))).append(';')
                                .append(done ? "Concluída" : "Em curso");
                    }
                    sb.append("\r\n");
                }
            }
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            Ui.toast("CSV exportado");
        } catch (Exception e) {
            Ui.toast("Erro na exportação: " + e.getMessage());
        }
    }

    private void backup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "registo_producao_copia_" + today() + ".json");
        startActivityForResult(i, REQ_BACKUP);
    }

    private void restore() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_RESTORE);
    }

    private static JSONArray tableToJson(Cursor c) throws Exception {
        JSONArray a = new JSONArray();
        while (c.moveToNext()) {
            JSONObject o = new JSONObject();
            for (int i = 0; i < c.getColumnCount(); i++) {
                if (c.getType(i) == Cursor.FIELD_TYPE_INTEGER) o.put(c.getColumnName(i), c.getLong(i));
                else o.put(c.getColumnName(i), c.isNull(i) ? "" : c.getString(i));
            }
            a.put(o);
        }
        return a;
    }

    private void writeBackup(Uri uri) {
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            JSONObject root = new JSONObject();
            root.put("app", "RegistoProducao");
            root.put("formato", 1);
            root.put("versao", versionName());
            root.put("criado", fmt(new Date(), "yyyy-MM-dd HH:mm"));
            try (Cursor c = db.getReadableDatabase().rawQuery("SELECT * FROM turnos", null)) {
                root.put("turnos", tableToJson(c));
            }
            try (Cursor c = db.getReadableDatabase().rawQuery("SELECT * FROM referencias", null)) {
                root.put("referencias", tableToJson(c));
            }
            JSONArray notas = entries("notas");
            root.put("notas", notas);
            root.put("avisos", entries("avisos"));
            JSONObject set = new JSONObject();
            set.put("accent", prefs.getInt("accent", 0));
            for (int i = 0; i < 3; i++) {
                String s = prefs.getString("shift_" + i, null);
                if (s != null) set.put("shift_" + i, s);
            }
            root.put("definicoes", set);
            JSONObject fotos = new JSONObject();
            for (int i = 0; i < notas.length(); i++) {
                JSONObject n = notas.optJSONObject(i);
                if (n == null) continue;
                for (String p : photosOf(n)) {
                    File f = new File(getFilesDir(), p);
                    if (f.exists() && !fotos.has(p)) fotos.put(p, Base64.encodeToString(readAll(new java.io.FileInputStream(f)), Base64.NO_WRAP));
                }
            }
            root.put("fotos", fotos);
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            Ui.toast("Cópia de segurança criada");
        } catch (Exception e) {
            Ui.toast("Erro ao criar cópia: " + e.getMessage());
        }
    }

    private void readBackup(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            JSONObject root = new JSONObject(new String(readAll(in), StandardCharsets.UTF_8));
            if (!"RegistoProducao".equals(root.optString("app"))) {
                Ui.toast("Este ficheiro não é uma cópia do Registo de Produção.");
                return;
            }
            android.database.sqlite.SQLiteDatabase w = db.getWritableDatabase();
            w.beginTransaction();
            try {
                w.delete("referencias", null, null);
                w.delete("turnos", null, null);
                insertAll(w, "turnos", root.getJSONArray("turnos"));
                insertAll(w, "referencias", root.getJSONArray("referencias"));
                w.setTransactionSuccessful();
            } finally {
                w.endTransaction();
            }
            SharedPreferences.Editor e = prefs.edit();
            e.putString("notas", root.optJSONArray("notas") != null ? root.getJSONArray("notas").toString() : "[]");
            e.putString("avisos", root.optJSONArray("avisos") != null ? root.getJSONArray("avisos").toString() : "[]");
            JSONObject set = root.optJSONObject("definicoes");
            if (set != null) {
                e.putInt("accent", set.optInt("accent", 0));
                for (int i = 0; i < 3; i++) if (set.has("shift_" + i)) e.putString("shift_" + i, set.getString("shift_" + i));
            }
            e.apply();
            JSONObject fotos = root.optJSONObject("fotos");
            if (fotos != null) {
                Iterator<String> it = fotos.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    if (!k.startsWith("foto_") || k.contains("/")) continue;
                    try (FileOutputStream fo = openFileOutput(k, MODE_PRIVATE)) {
                        fo.write(Base64.decode(fotos.getString(k), Base64.DEFAULT));
                    }
                }
            }
            Ui.accent = Ui.ACCENTS[Math.max(0, Math.min(Ui.ACCENTS.length - 1, prefs.getInt("accent", 0)))];
            Ui.toast("Cópia restaurada");
            switchTab(0);
        } catch (Exception e) {
            Ui.toast("Erro ao restaurar: " + e.getMessage());
        }
    }

    private static void insertAll(android.database.sqlite.SQLiteDatabase w, String table, JSONArray rows) throws Exception {
        for (int i = 0; i < rows.length(); i++) {
            JSONObject o = rows.getJSONObject(i);
            android.content.ContentValues v = new android.content.ContentValues();
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object val = o.get(k);
                if (val instanceof Number) v.put(k, ((Number) val).longValue());
                else v.put(k, String.valueOf(val));
            }
            w.insertOrThrow(table, null, v);
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = i.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }

    // ======================================================================
    // Atualizações (GitHub Releases)
    // ======================================================================

    private void autoCheckUpdate() {
        long last = prefs.getLong("last_update_check", 0);
        if (System.currentTimeMillis() - last < 6 * 3600_000L) return;
        prefs.edit().putLong("last_update_check", System.currentTimeMillis()).apply();
        checkUpdate(false);
    }

    private void checkUpdate(boolean manual) {
        if (manual) Ui.toast("A procurar atualizações...");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(UPDATE_URL).openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", "RegistoProducao");
                String body;
                try (InputStream in = c.getInputStream()) {
                    body = new String(readAll(in), StandardCharsets.UTF_8);
                } finally {
                    c.disconnect();
                }
                JSONObject rel = new JSONObject(body);
                String tag = rel.getString("tag_name");
                String notes = rel.optString("body", "");
                String apk = null;
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.getString("name").endsWith(".apk")) apk = a.getString("browser_download_url");
                }
                final String url = apk;
                boolean newer = compareVersion(tag, versionName()) > 0 && url != null;
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    if (newer) updateSheet(tag, notes, url);
                    else if (manual) Ui.toast("Já tens a versão mais recente (" + versionName() + ").");
                });
            } catch (Exception e) {
                if (manual) runOnUiThread(() -> Ui.toast("Não foi possível verificar atualizações."));
            }
        }).start();
    }

    private void updateSheet(String tag, String notes, String url) {
        LinearLayout c = Ui.vbox();
        LinearLayout g = Ui.group();
        Ui.addRow(g, Ui.row("download", Ui.BLUE, "Versão " + tag.replaceFirst("^v", ""),
                "Instalada: " + versionName(), null, false, null), 59);
        if (!notes.trim().isEmpty()) {
            TextView n = Ui.text(notes.trim(), 15, Ui.LABEL2);
            n.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(14));
            Ui.addRow(g, n, 16);
        }
        c.addView(g);
        Dialog[] d = new Dialog[1];
        c.addView(Ui.primary("Atualizar agora", v -> {
            d[0].dismiss();
            downloadUpdate(url, tag);
        }));
        d[0] = Ui.sheet("Atualização disponível", c, null, null);
        d[0].show();
    }

    private void downloadUpdate(String url, String tag) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Ui.toast("Autoriza a instalação de apps desta origem e volta a tentar.");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        try {
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setTitle("Registo de Produção " + tag);
            r.setMimeType("application/vnd.android.package-archive");
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "RegistoProducao_" + tag + ".apk");
            long id = dm.enqueue(r);
            Ui.toast("A descarregar atualização...");
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
                        if (c.moveToFirst()) {
                            int st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                            if (st == DownloadManager.STATUS_SUCCESSFUL) {
                                Intent i = new Intent(Intent.ACTION_VIEW);
                                i.setDataAndType(dm.getUriForDownloadedFile(id), "application/vnd.android.package-archive");
                                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                                try {
                                    startActivity(i);
                                } catch (Exception e) {
                                    Ui.toast("Abre a transferência concluída para instalar.");
                                }
                                return;
                            }
                            if (st == DownloadManager.STATUS_FAILED) {
                                Ui.toast("Falha na transferência.");
                                return;
                            }
                        }
                    }
                    handler.postDelayed(this, 1000);
                }
            }, 1000);
        } catch (Exception e) {
            Ui.toast("Não foi possível descarregar.");
        }
    }

    static int compareVersion(String a, String b) {
        String[] x = a.replaceFirst("^v", "").split("\\."), y = b.replaceFirst("^v", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? parseIntSafe(x[i]) : 0, q = i < y.length ? parseIntSafe(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("\\D", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    // ======================================================================
    // Utilitários
    // ======================================================================

    private JSONArray entries(String key) {
        try {
            return new JSONArray(prefs.getString(key, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void store(String key, JSONArray a) {
        prefs.edit().putString(key, a.toString()).apply();
    }

    private View empty(String iconName, String title, String sub) {
        LinearLayout l = Ui.vbox();
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setPadding(Ui.dp(40), Ui.dp(50), Ui.dp(40), Ui.dp(20));
        Icon i = Ui.icon(iconName, 0xFF48484A, 54);
        i.setStroke(1.4f);
        l.addView(i);
        TextView t = Ui.bold(title, 20, Ui.LABEL);
        t.setPadding(0, Ui.dp(14), 0, Ui.dp(6));
        t.setGravity(Gravity.CENTER);
        l.addView(t);
        TextView s = Ui.text(sub, 15, Ui.GRAY);
        s.setGravity(Gravity.CENTER);
        l.addView(s);
        return l;
    }

    private String shiftIcon(String name) {
        for (int i = 0; i < 3; i++) if (SHIFT_NAMES[i].equalsIgnoreCase(name)) return SHIFT_ICONS[i];
        return "clock";
    }

    private int shiftColor(String name) {
        for (int i = 0; i < 3; i++) if (SHIFT_NAMES[i].equalsIgnoreCase(name)) return SHIFT_COLORS[i];
        return Ui.TEAL;
    }

    /** Início e fim do turno em milissegundos (o fim passa para o dia seguinte se for antes do início). */
    private long[] shiftWindow(String date, String start, String end) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
            long s = f.parse(normalDate(date) + " " + start).getTime();
            long e = f.parse(normalDate(date) + " " + end).getTime();
            if (e <= s) e += 86400000L;
            return new long[]{s, e};
        } catch (Exception ex) {
            return null;
        }
    }

    private static String duration(long ms) {
        long m = ms / 60000;
        return m >= 60 ? (m / 60) + " h " + String.format(Locale.ROOT, "%02d", m % 60) + " min" : m + " min";
    }

    private interface DateCb {
        void on(String v);
    }

    private void pickDate(String current, DateCb cb) {
        Calendar c = Calendar.getInstance();
        c.setTime(parseIso(current));
        DatePickerDialog d = new DatePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                (v, y, m, day) -> cb.on(String.format(Locale.ROOT, "%04d-%02d-%02d", y, m + 1, day)),
                c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        d.show();
    }

    private void pickTime(String current, DateCb cb) {
        int h = 8, m = 0;
        try {
            String[] p = current.split(":");
            h = Integer.parseInt(p[0]);
            m = Integer.parseInt(p[1]);
        } catch (Exception ignored) {
        }
        new TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                (v, hh, mm) -> cb.on(String.format(Locale.ROOT, "%02d:%02d", hh, mm)), h, m, true).show();
    }

    static String today() {
        return iso(new Date());
    }

    static String iso(Date d) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(d);
    }

    static Date parseIso(String s) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(normalDate(s));
        } catch (Exception e) {
            return new Date();
        }
    }

    /** Aceita yyyy-MM-dd, yyyy-M-d, dd/MM/yyyy e dd-MM-yyyy (formatos das versões anteriores). */
    static String normalDate(String s) {
        if (s == null) return "";
        s = s.trim();
        String[] fmts = {"yyyy-M-d", "dd/MM/yyyy", "dd-MM-yyyy"};
        for (String f : fmts) {
            try {
                SimpleDateFormat p = new SimpleDateFormat(f, Locale.ROOT);
                p.setLenient(false);
                java.text.ParsePosition pos = new java.text.ParsePosition(0);
                Date d = p.parse(s, pos);
                if (d != null && pos.getIndex() == s.length()) return iso(d);
            } catch (Exception ignored) {
            }
        }
        return s;
    }

    static String fmt(Date d, String pattern) {
        return new SimpleDateFormat(pattern, PT).format(d);
    }

    static String prettyDate(String isoDate) {
        String n = normalDate(isoDate);
        String td = today();
        if (n.equals(td)) return "Hoje";
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, -1);
        if (n.equals(iso(c.getTime()))) return "Ontem";
        c.add(Calendar.DAY_OF_MONTH, 2);
        if (n.equals(iso(c.getTime()))) return "Amanhã";
        Date d = parseIso(n);
        boolean sameYear = n.startsWith(td.substring(0, 4));
        return fmt(d, sameYear ? "EEE, d MMM" : "d MMM yyyy").replace(".", "");
    }

    static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String weekStart(int offset) {
        Calendar c = Calendar.getInstance();
        int dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        c.add(Calendar.DAY_OF_MONTH, -dow + offset * 7);
        return iso(c.getTime());
    }

    static String weekEnd(int offset) {
        Calendar c = Calendar.getInstance();
        c.setTime(parseIso(weekStart(offset)));
        c.add(Calendar.DAY_OF_MONTH, 6);
        return iso(c.getTime());
    }

    /** TextWatcher simplificado. */
    static class SimpleWatcher implements TextWatcher {
        private final Runnable r;

        SimpleWatcher(Runnable r) {
            this.r = r;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int a, int b, int c) {
        }

        @Override
        public void onTextChanged(CharSequence s, int a, int b, int c) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            r.run();
        }
    }
}
