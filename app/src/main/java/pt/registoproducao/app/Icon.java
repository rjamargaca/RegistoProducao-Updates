package pt.registoproducao.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

/** Ícones de linha desenhados em código (grelha 24x24), ao estilo SF Symbols. */
public class Icon extends View {

    private static final Map<String, String> PATHS = new HashMap<>();

    static {
        PATHS.put("home", "M3,11 L12,3.5 L21,11 M5.5,9.5 L5.5,20 L18.5,20 L18.5,9.5 M10,20 L10,14 L14,14 L14,20");
        PATHS.put("calendar", "M5,5 L19,5 Q21,5 21,7 L21,19 Q21,21 19,21 L5,21 Q3,21 3,19 L3,7 Q3,5 5,5 Z M3,10 L21,10 M8,3 L8,7 M16,3 L16,7");
        PATHS.put("work", "M5,7 L19,7 Q21,7 21,9 L21,18 Q21,20 19,20 L5,20 Q3,20 3,18 L3,9 Q3,7 5,7 Z M9,7 L9,5 L15,5 L15,7 M3,13 L21,13");
        PATHS.put("note", "M7,3 L17,3 Q19,3 19,5 L19,19 Q19,21 17,21 L7,21 Q5,21 5,19 L5,5 Q5,3 7,3 Z M8.5,8 L15.5,8 M8.5,12 L15.5,12 M8.5,16 L12.5,16");
        PATHS.put("bell", "M6,16 L6,11 C6,7.5 8.5,5 12,5 C15.5,5 18,7.5 18,11 L18,16 L20,18 L4,18 Z M10,20.5 Q12,22 14,20.5 M12,3 L12,5");
        PATHS.put("chart", "M4,20 L20,20 M6.5,20 L6.5,13 M11,20 L11,7 M15.5,20 L15.5,11 M20,20 L20,4");
        PATHS.put("clock", "M12,7 L12,12 L15.5,14");
        PATHS.put("share", "M12,3 L12,15 M8,7 L12,3 L16,7 M5,11 L5,20 L19,20 L19,11");
        PATHS.put("download", "M12,4 L12,16 M8,12 L12,16 L16,12 M5,20 L19,20");
        PATHS.put("camera", "M5,7 L19,7 Q21,7 21,9 L21,18 Q21,20 19,20 L5,20 Q3,20 3,18 L3,9 Q3,7 5,7 Z M8,7 L9.5,4.5 L14.5,4.5 L16,7");
        PATHS.put("trash", "M4,7 L20,7 M9.5,7 L9.5,4 L14.5,4 L14.5,7 M6,7 L7,20 L17,20 L18,7 M10,11 L10,16 M14,11 L14,16");
        PATHS.put("plus", "M12,5 L12,19 M5,12 L19,12");
        PATHS.put("minus", "M5,12 L19,12");
        PATHS.put("check", "M5,12.5 L10,17 L19,7");
        PATHS.put("chevron", "M9,5 L16,12 L9,19");
        PATHS.put("back", "M15,4 L7,12 L15,20");
        PATHS.put("search", "M15,15 L20.5,20.5");
        PATHS.put("box", "M12,3 L20,7.5 L20,16.5 L12,21 L4,16.5 L4,7.5 Z M4,7.5 L12,12 L20,7.5 M12,12 L12,21");
        PATHS.put("doc", "M6,3 L14,3 L19,8 L19,21 L6,21 Z M14,3 L14,8 L19,8 M9,13 L16,13 M9,17 L16,17");
        PATHS.put("flag", "M5,21 L5,4 M5,4 L17,4 L14.5,8 L17,12 L5,12");
        PATHS.put("play", "M8,5 L19,12 L8,19 Z");
        PATHS.put("refresh", "M20,5 L20,10 L15,10");
        PATHS.put("history", "M4,5 L4,10 L9,10 M12,8 L12,12 L15,14");
        PATHS.put("gear", "");
        PATHS.put("dot", "");
        PATHS.put("sun", "M12,2.5 L12,4.5 M12,19.5 L12,21.5 M2.5,12 L4.5,12 M19.5,12 L21.5,12 M5.3,5.3 L6.7,6.7 M17.3,17.3 L18.7,18.7 M5.3,18.7 L6.7,17.3 M17.3,6.7 L18.7,5.3");
        PATHS.put("sunset", "M3,18 L21,18 M7,18 Q7,12 12,12 Q17,12 17,18 M12,5 L12,8 M5,10 L6.5,11.5 M19,10 L17.5,11.5 M7,21 L17,21");
        PATHS.put("moon", "M19,14.5 C17.5,18.5 13,20.5 9,19 C5,17.5 3,13 4.5,9 C5.5,6.5 7.5,4.8 10,4.2 C8.5,7.5 9.5,11.5 12.5,13.5 C14.5,14.8 17,15 19,14.5 Z");
        PATHS.put("photo", "M5,4 L19,4 Q21,4 21,6 L21,18 Q21,20 19,20 L5,20 Q3,20 3,18 L3,6 Q3,4 5,4 Z M3,16 L8.5,11 L13,15.5 L16,13 L21,17.5");
        PATHS.put("palette", "");
        PATHS.put("edit", "M4,20 L4,16 L15.5,4.5 Q16.5,3.5 17.5,4.5 L19.5,6.5 Q20.5,7.5 19.5,8.5 L8,20 Z M13.5,6.5 L17.5,10.5");
        PATHS.put("close", "M6,6 L18,18 M18,6 L6,18");
        PATHS.put("upload", "M12,16 L12,4 M8,8 L12,4 L16,8 M5,20 L19,20");
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String name;
    private int color;
    private float stroke = 1.8f;

    public Icon(Context c, String name, int color) {
        super(c);
        this.name = name;
        this.color = color;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setColor(int color) {
        this.color = color;
        invalidate();
    }

    public void setStroke(float s) {
        stroke = s;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float size = Math.min(w, h);
        float s = size / 24f;
        canvas.save();
        canvas.translate((w - size) / 2f, (h - size) / 2f);
        canvas.scale(s, s);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);

        switch (name) {
            case "clock":
            case "history":
                canvas.drawCircle(12, 12, 8.5f, paint);
                break;
            case "search":
                canvas.drawCircle(10.5f, 10.5f, 6.2f, paint);
                break;
            case "camera":
                canvas.drawCircle(12, 13.5f, 3.6f, paint);
                break;
            case "sun":
                canvas.drawCircle(12, 12, 4.2f, paint);
                break;
            case "refresh": {
                RectF r = new RectF(4, 4, 20, 20);
                canvas.drawArc(r, -30, 300, false, paint);
                break;
            }
            case "gear": {
                canvas.drawCircle(12, 12, 3.2f, paint);
                canvas.drawCircle(12, 12, 7.2f, paint);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    canvas.drawLine(12 + (float) Math.cos(a) * 7.2f, 12 + (float) Math.sin(a) * 7.2f,
                            12 + (float) Math.cos(a) * 9.8f, 12 + (float) Math.sin(a) * 9.8f, paint);
                }
                break;
            }
            case "palette":
            case "dot":
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12, 12, name.equals("dot") ? 5f : 8f, paint);
                break;
            default:
                break;
        }
        String d = PATHS.get(name);
        if (d != null && !d.isEmpty()) {
            if (name.equals("play") || name.equals("moon")) paint.setStyle(Paint.Style.FILL_AND_STROKE);
            canvas.drawPath(parse(d), paint);
        }
        canvas.restore();
    }

    /** Parser mínimo para caminhos SVG absolutos (M, L, H, V, Q, C, Z). */
    static Path parse(String d) {
        Path p = new Path();
        String[] tk = d.replace(",", " ").trim().split("\\s+");
        float cx = 0, cy = 0;
        char cmd = 'M';
        int i = 0;
        while (i < tk.length) {
            String t = tk[i];
            if (Character.isLetter(t.charAt(0))) {
                cmd = t.charAt(0);
                t = t.substring(1);
                if (t.isEmpty()) {
                    i++;
                    if (cmd == 'Z') {
                        p.close();
                        continue;
                    }
                } else {
                    tk[i] = t;
                }
            }
            switch (cmd) {
                case 'M':
                    cx = f(tk[i]); cy = f(tk[i + 1]); p.moveTo(cx, cy); i += 2; cmd = 'L';
                    break;
                case 'L':
                    cx = f(tk[i]); cy = f(tk[i + 1]); p.lineTo(cx, cy); i += 2;
                    break;
                case 'H':
                    cx = f(tk[i]); p.lineTo(cx, cy); i += 1;
                    break;
                case 'V':
                    cy = f(tk[i]); p.lineTo(cx, cy); i += 1;
                    break;
                case 'Q':
                    p.quadTo(f(tk[i]), f(tk[i + 1]), f(tk[i + 2]), f(tk[i + 3]));
                    cx = f(tk[i + 2]); cy = f(tk[i + 3]); i += 4;
                    break;
                case 'C':
                    p.cubicTo(f(tk[i]), f(tk[i + 1]), f(tk[i + 2]), f(tk[i + 3]), f(tk[i + 4]), f(tk[i + 5]));
                    cx = f(tk[i + 4]); cy = f(tk[i + 5]); i += 6;
                    break;
                default:
                    i++;
            }
        }
        return p;
    }

    private static float f(String s) {
        return Float.parseFloat(s);
    }
}
