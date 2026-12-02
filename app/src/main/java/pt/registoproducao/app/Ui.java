package pt.registoproducao.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Sistema de design: paleta escura ao estilo iOS e componentes reutilizáveis. */
public final class Ui {

    // Paleta iOS (modo escuro)
    public static final int BG = 0xFF000000;
    public static final int CELL = 0xFF1C1C1E;
    public static final int CELL2 = 0xFF2C2C2E;
    public static final int FILL = 0xFF3A3A3C;
    public static final int SEP = 0xFF38383A;
    public static final int LABEL = 0xFFFFFFFF;
    public static final int LABEL2 = 0x99EBEBF5;
    public static final int LABEL3 = 0x4DEBEBF5;
    public static final int GRAY = 0xFF8E8E93;
    public static final int RED = 0xFFFF453A;
    public static final int GREEN = 0xFF30D158;
    public static final int ORANGE = 0xFFFF9F0A;
    public static final int BLUE = 0xFF0A84FF;
    public static final int PURPLE = 0xFFBF5AF2;
    public static final int TEAL = 0xFF64D2FF;
    public static final int YELLOW = 0xFFFFD60A;
    public static final int INDIGO = 0xFF5E5CE6;
    public static final int PINK = 0xFFFF375F;

    public static final String[] ACCENT_NAMES = {"Lima", "Azul", "Laranja", "Verde", "Roxo", "Rosa"};
    public static final int[] ACCENTS = {0xFFE7FA35, BLUE, ORANGE, GREEN, PURPLE, PINK};

    /** Cor de destaque escolhida nas Definições. */
    public static int accent = ACCENTS[0];

    private static float density = 1f;
    private static Activity act;

    private Ui() {
    }

    public static void init(Activity a) {
        act = a;
        density = a.getResources().getDisplayMetrics().density;
    }

    public static int dp(float v) {
        return Math.round(v * density);
    }

    /** Texto legível sobre a cor de destaque (preto em cores claras, branco nas escuras). */
    public static int onAccent() {
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        return (0.299 * r + 0.587 * g + 0.114 * b) > 160 ? Color.BLACK : Color.WHITE;
    }

    public static int alpha(int color, float a) {
        return (Math.round(a * 255) << 24) | (color & 0x00FFFFFF);
    }

    public static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    public static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** Fundo com efeito de toque (destaque cinzento ao estilo iOS). */
    public static RippleDrawable pressable(int color, float radiusDp) {
        GradientDrawable mask = round(Color.WHITE, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), round(color, radiusDp), mask);
    }

    public static void haptic(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    // ---------- Texto ----------

    public static TextView text(String s, float sp, int color) {
        TextView t = new TextView(act);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    public static TextView bold(String s, float sp, int color) {
        TextView t = text(s, sp, color);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    public static TextView medium(String s, float sp, int color) {
        TextView t = text(s, sp, color);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    // ---------- Layout ----------

    public static LinearLayout vbox() {
        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout hbox() {
        LinearLayout l = new LinearLayout(act);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams match() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, int l, int t, int r, int b) {
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    public static View space(int hDp) {
        View v = new View(act);
        v.setLayoutParams(lp(1, dp(hDp)));
        return v;
    }

    public static Icon icon(String name, int color, int sizeDp) {
        Icon i = new Icon(act, name, color);
        i.setLayoutParams(lp(dp(sizeDp), dp(sizeDp)));
        return i;
    }

    /** Quadrado colorido com ícone branco, como nas Definições do iPhone. */
    public static FrameLayout badge(String iconName, int color) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(round(color, 7));
        Icon i = new Icon(act, iconName, Color.WHITE);
        i.setStroke(2.1f);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER);
        f.addView(i, p);
        f.setLayoutParams(lp(dp(29), dp(29)));
        return f;
    }

    // ---------- Secções agrupadas (inset grouped) ----------

    /** Cabeçalho de secção em maiúsculas pequenas. */
    public static TextView sectionHeader(String s) {
        TextView t = text(s.toUpperCase(), 13, GRAY);
        t.setLetterSpacing(0.02f);
        t.setLayoutParams(margins(match(), 32, 22, 32, 7));
        return t;
    }

    public static TextView sectionFooter(String s) {
        TextView t = text(s, 13, GRAY);
        t.setLayoutParams(margins(match(), 32, 7, 32, 0));
        return t;
    }

    /** Grupo de células com cantos arredondados. Adicionar linhas com {@link #addRow}. */
    public static LinearLayout group() {
        LinearLayout g = vbox();
        g.setBackground(round(CELL, 12));
        g.setClipToOutline(true);
        g.setLayoutParams(margins(match(), 16, 0, 16, 0));
        return g;
    }

    /** Adiciona uma linha ao grupo, com separador fino recuado (exceto na primeira). */
    public static void addRow(LinearLayout group, View row, int insetDp) {
        if (group.getChildCount() > 0) {
            View sep = new View(act);
            sep.setBackgroundColor(SEP);
            LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
            p.leftMargin = dp(insetDp);
            group.addView(sep, p);
        }
        group.addView(row, match());
    }

    /**
     * Linha ao estilo das Definições: ícone opcional, título, subtítulo, valor e seta.
     */
    public static LinearLayout row(String iconName, int iconColor, String title, String subtitle, String value,
                                   boolean chevron, View.OnClickListener click) {
        LinearLayout r = hbox();
        r.setMinimumHeight(dp(subtitle == null ? 46 : 60));
        r.setPadding(dp(16), dp(9), dp(14), dp(9));
        if (iconName != null) {
            FrameLayout b = badge(iconName, iconColor);
            ((LinearLayout.LayoutParams) b.getLayoutParams()).rightMargin = dp(14);
            r.addView(b);
        }
        LinearLayout txt = vbox();
        TextView t = text(title, 17, LABEL);
        t.setSingleLine(subtitle == null);
        t.setEllipsize(TextUtils.TruncateAt.END);
        txt.addView(t);
        if (subtitle != null) {
            TextView s = text(subtitle, 14, LABEL2);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setPadding(0, dp(3), 0, 0);
            txt.addView(s);
        }
        r.addView(txt, weight(1));
        if (value != null) {
            TextView v = text(value, 17, GRAY);
            v.setPadding(dp(8), 0, dp(4), 0);
            r.addView(v);
        }
        if (chevron) {
            Icon c = icon("chevron", LABEL3, 14);
            c.setStroke(2.6f);
            r.addView(c);
        }
        if (click != null) {
            r.setBackground(pressable(CELL, 0));
            r.setOnClickListener(v -> {
                haptic(v);
                click.onClick(v);
            });
        }
        return r;
    }

    /** Linha de ação centrada (ex.: "Eliminar" a vermelho). */
    public static TextView actionRow(String label, int color, View.OnClickListener click) {
        TextView t = text(label, 17, color);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(46));
        t.setPadding(dp(16), dp(12), dp(16), dp(12));
        t.setBackground(pressable(CELL, 0));
        t.setOnClickListener(v -> {
            haptic(v);
            click.onClick(v);
        });
        return t;
    }

    // ---------- Botões ----------

    /** Botão principal preenchido com a cor de destaque. */
    public static TextView primary(String label, View.OnClickListener click) {
        TextView t = bold(label, 17, onAccent());
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(50));
        t.setBackground(pressable(accent, 14));
        t.setOnClickListener(v -> {
            haptic(v);
            click.onClick(v);
        });
        t.setLayoutParams(margins(match(), 16, 12, 16, 0));
        return t;
    }

    /** Botão secundário com fundo cinzento e texto colorido. */
    public static TextView tinted(String label, int color, View.OnClickListener click) {
        TextView t = medium(label, 17, color);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(50));
        t.setBackground(pressable(CELL, 14));
        t.setOnClickListener(v -> {
            haptic(v);
            click.onClick(v);
        });
        t.setLayoutParams(margins(match(), 16, 10, 16, 0));
        return t;
    }

    /** Botão pequeno em forma de cápsula. */
    public static TextView pill(String label, int bg, int fg, View.OnClickListener click) {
        TextView t = medium(label, 15, fg);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        t.setBackground(pressable(bg, 20));
        t.setOnClickListener(v -> {
            haptic(v);
            click.onClick(v);
        });
        return t;
    }

    /** Botão circular com ícone (para cabeçalhos). */
    public static FrameLayout circleButton(String iconName, int color, View.OnClickListener click) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), oval(CELL2), oval(Color.WHITE)));
        Icon i = new Icon(act, iconName, color);
        i.setStroke(2.2f);
        f.addView(i, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        f.setLayoutParams(lp(dp(34), dp(34)));
        f.setOnClickListener(v -> {
            haptic(v);
            click.onClick(v);
        });
        return f;
    }

    // ---------- Campos ----------

    public static EditText field(String hint, String value, boolean numeric) {
        EditText e = new EditText(act);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        e.setTextColor(LABEL);
        e.setHintTextColor(LABEL3);
        e.setBackground(null);
        e.setPadding(dp(16), dp(13), dp(16), dp(13));
        e.setSingleLine(true);
        e.setInputType(numeric ? InputType.TYPE_CLASS_NUMBER
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    public static EditText area(String hint, String value, int minLines) {
        EditText e = field(hint, value, false);
        e.setSingleLine(false);
        e.setMinLines(minLines);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return e;
    }

    /** Campo de pesquisa arredondado com lupa. */
    public static LinearLayout searchBar(EditText[] out, String hint) {
        LinearLayout box = hbox();
        box.setBackground(round(CELL2, 10));
        box.setPadding(dp(10), 0, dp(6), 0);
        box.addView(icon("search", GRAY, 17));
        EditText e = field(hint, "", false);
        e.setPadding(dp(8), dp(9), dp(8), dp(9));
        box.addView(e, weight(1));
        box.setLayoutParams(margins(match(), 16, 4, 16, 4));
        out[0] = e;
        return box;
    }

    /** Controlo segmentado ao estilo iOS. */
    public static LinearLayout segmented(String[] items, int selected, java.util.function.IntConsumer onPick) {
        LinearLayout box = hbox();
        box.setBackground(round(CELL2, 9));
        box.setPadding(dp(2), dp(2), dp(2), dp(2));
        TextView[] views = new TextView[items.length];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView t = medium(items[i], 14, LABEL);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(7), 0, dp(7));
            views[i] = t;
            t.setOnClickListener(v -> {
                haptic(v);
                for (int k = 0; k < views.length; k++) {
                    views[k].setBackground(k == idx ? round(0xFF636366, 7) : null);
                }
                onPick.accept(idx);
            });
            t.setBackground(i == selected ? round(0xFF636366, 7) : null);
            box.addView(t, weight(1));
        }
        return box;
    }

    // ---------- Folhas (bottom sheets) ----------

    /** Folha inferior com cantos arredondados, título e conteúdo deslizável. */
    public static Dialog sheet(String title, View content, String actionLabel, Runnable onAction) {
        Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = vbox();
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1C1C1E);
        float r = dp(14);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        root.setBackground(bg);
        root.setPadding(0, dp(8), 0, dp(24));

        View grab = new View(act);
        grab.setBackground(round(0xFF48484A, 3));
        LinearLayout.LayoutParams gp = lp(dp(36), dp(5));
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(grab, gp);

        LinearLayout head = hbox();
        head.setPadding(dp(16), dp(10), dp(16), dp(6));
        TextView cancel = text("Cancelar", 17, accent);
        cancel.setOnClickListener(v -> d.dismiss());
        head.addView(cancel, weight(1));
        TextView t = bold(title, 17, LABEL);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(t, weight(2));
        TextView ok = bold(actionLabel == null ? "" : actionLabel, 17, accent);
        ok.setGravity(Gravity.END);
        if (onAction != null) ok.setOnClickListener(v -> {
            haptic(v);
            onAction.run();
        });
        head.addView(ok, weight(1));
        root.addView(head, match());

        ScrollView sv = new ScrollView(act);
        sv.setFillViewport(false);
        LinearLayout inner = vbox();
        inner.setPadding(0, dp(6), 0, dp(6));
        inner.addView(content, match());
        sv.addView(inner);
        root.addView(sv, match());

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            w.setDimAmount(0.55f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        return d;
    }

    /** Folha de ações iOS: lista de opções e botão Cancelar separado. */
    public static Dialog actionSheet(String title, String[] labels, int[] colors, java.util.function.IntConsumer onPick) {
        Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = vbox();
        root.setPadding(dp(8), 0, dp(8), dp(12));

        LinearLayout g = vbox();
        g.setBackground(round(0xFF2C2C2E, 14));
        g.setClipToOutline(true);
        if (title != null) {
            TextView t = text(title, 13, GRAY);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(16), dp(14), dp(16), dp(14));
            g.addView(t, match());
        }
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            if (g.getChildCount() > 0) {
                View sep = new View(act);
                sep.setBackgroundColor(0xFF48484A);
                g.addView(sep, lp(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f))));
            }
            TextView b = text(labels[i], 20, colors[i]);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(16), 0, dp(16));
            b.setBackground(pressable(0xFF2C2C2E, 0));
            b.setOnClickListener(v -> {
                haptic(v);
                d.dismiss();
                onPick.accept(idx);
            });
            g.addView(b, match());
        }
        root.addView(g, match());

        TextView cancel = bold("Cancelar", 20, accent);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(16), 0, dp(16));
        cancel.setBackground(pressable(0xFF2C2C2E, 14));
        cancel.setOnClickListener(v -> d.dismiss());
        root.addView(cancel, margins(match(), 0, 8, 0, 0));

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            w.setDimAmount(0.55f);
        }
        d.show();
        return d;
    }

    /** Confirmação destrutiva: "Eliminar" a vermelho + Cancelar. */
    public static void confirm(String title, String action, Runnable onYes) {
        actionSheet(title, new String[]{action}, new int[]{RED}, i -> onYes.run());
    }

    /** Pequeno aviso flutuante (substitui o Toast). */
    public static void toast(String msg) {
        android.widget.Toast.makeText(act, msg, android.widget.Toast.LENGTH_SHORT).show();
    }
}
