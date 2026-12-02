package pt.registoproducao.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Gráfico de barras (peças feitas, com a parte defeituosa a vermelho no topo) ao estilo da app Saúde. */
public class BarChart extends View {

    private final int[] good;
    private final int[] bad;
    private final String[] labels;
    private final int highlight;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BarChart(Context c, int[] good, int[] bad, String[] labels, int highlight) {
        super(c);
        this.good = good;
        this.bad = bad;
        this.labels = labels;
        this.highlight = highlight;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float labelH = Ui.dp(22), top = Ui.dp(22), right = Ui.dp(34);
        float chartH = h - labelH - top;
        int n = good.length;
        int max = 0;
        // good[] = peças feitas (total); bad[] = das quais com defeito
        for (int i = 0; i < n; i++) max = Math.max(max, good[i]);
        int scale = niceMax(max);

        // Linhas de grelha + valores à direita
        p.setTextSize(Ui.dp(11));
        p.setTextAlign(Paint.Align.LEFT);
        for (int k = 0; k <= 2; k++) {
            float y = top + chartH - chartH * k / 2f;
            p.setColor(k == 0 ? 0xFF48484A : 0xFF2C2C2E);
            p.setStrokeWidth(Ui.dp(1));
            p.setPathEffect(k == 0 ? null : new android.graphics.DashPathEffect(new float[]{Ui.dp(3), Ui.dp(3)}, 0));
            canvas.drawLine(0, y, w - right + Ui.dp(4), y, p);
            p.setPathEffect(null);
            p.setColor(Ui.GRAY);
            canvas.drawText(String.valueOf(scale * k / 2), w - right + Ui.dp(8), y + Ui.dp(4), p);
        }

        float slot = (w - right) / n;
        float bw = Math.min(Ui.dp(26), slot * 0.58f);
        float radius = Math.min(bw / 2f, Ui.dp(5));
        boolean dense = n > 12;
        for (int i = 0; i < n; i++) {
            float cx = slot * i + slot / 2f;
            float total = good[i];
            float hb = scale == 0 ? 0 : chartH * total / scale;
            float hd = scale == 0 ? 0 : chartH * bad[i] / scale;
            float base = top + chartH;
            boolean hi = i == highlight;
            if (total > 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(hi || highlight < 0 ? Ui.accent : Ui.alpha(Ui.accent, 0.55f));
                canvas.drawRoundRect(new RectF(cx - bw / 2, base - hb, cx + bw / 2, base), radius, radius, p);
                if (bad[i] > 0) {
                    p.setColor(Ui.RED);
                    float y0 = base - hb;
                    canvas.drawRoundRect(new RectF(cx - bw / 2, y0, cx + bw / 2, y0 + Math.max(hd, Ui.dp(3))), radius, radius, p);
                }
                if (!dense) {
                    p.setColor(Ui.LABEL);
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTextSize(Ui.dp(11));
                    canvas.drawText(String.valueOf((int) total), cx, base - hb - Ui.dp(6), p);
                }
            } else {
                p.setColor(0xFF2C2C2E);
                canvas.drawRoundRect(new RectF(cx - bw / 2, base - Ui.dp(3), cx + bw / 2, base), radius, radius, p);
            }
            if (!dense || i % 5 == 0 || i == n - 1) {
                p.setColor(hi ? Ui.LABEL : Ui.GRAY);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(Ui.dp(12));
                canvas.drawText(labels[i], cx, h - Ui.dp(5), p);
            }
        }
    }

    private static int niceMax(int v) {
        if (v <= 0) return 10;
        double mag = Math.pow(10, Math.floor(Math.log10(v)));
        double[] steps = {1, 2, 2.5, 5, 10};
        for (double s : steps) if (s * mag >= v) return (int) Math.ceil(s * mag);
        return (int) (10 * mag);
    }
}
