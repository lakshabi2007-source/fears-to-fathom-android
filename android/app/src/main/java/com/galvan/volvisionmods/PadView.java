package com.galvan.volvisionmods;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.SweepGradient;
import android.util.SparseArray;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

/**
 * GALVAN's touch controls, all drawn by code. Shadow Xavier's layout: round buttons with a picture and the action's name, in
 * the style the player chose (PadLook: hold the star, STYLE). Each one presses a gamepad button or a key (the player can change which, and move it: the pencil, or hold the star).
 * The star switches to a whole gamepad and back. The two sticks are not drawn: a thumb put down anywhere on the left half
 * (not on a button) moves, on the right half looks; the stick's middle is where the thumb came down and follows it when it
 * goes too far. A thumb that holds a button on the right half can look around too. A short tap on a free place is a mouse
 * click (the game's menus).
 */
public class PadView extends View {
    static final int DPAD_UP = 0x1, DPAD_DOWN = 0x2, DPAD_LEFT = 0x4, DPAD_RIGHT = 0x8;
    static final int START = 0x10, BACK = 0x20, LS = 0x40, RS = 0x80, LB = 0x100, RB = 0x200;
    static final int A = 0x1000, B = 0x2000, X = 0x4000, Y = 0x8000;
    static final int LT = 1 << 16, RT = 1 << 17, KEY = 1 << 24;          // KEY | a Windows key code: a key, not the gamepad

    private static final String[] BIND_NAMES = { "A", "B", "X", "Y", "LB", "RB", "LT", "RT", "L3", "R3", "Up", "Down", "Left", "Right", "Select", "Start",
        "Space", "Shift", "Ctrl", "Alt", "Tab", "Q", "E", "R", "F", "C", "V", "X key", "Z", "G", "T", "1", "2", "3", "4", "Esc" };
    private static final int[] BINDS = { A, B, X, Y, LB, RB, LT, RT, LS, RS, DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT, BACK, START,
        KEY | 0x20, KEY | 0x10, KEY | 0x11, KEY | 0x12, KEY | 0x09, KEY | 'Q', KEY | 'E', KEY | 'R', KEY | 'F', KEY | 'C', KEY | 'V', KEY | 'X', KEY | 'Z',
        KEY | 'G', KEY | 'T', KEY | '1', KEY | '2', KEY | '3', KEY | '4', KEY | 0x1B };
    private static String bindName(int b) { for (int i = 0; i < BINDS.length; i++) if (BINDS[i] == b) return BIND_NAMES[i]; return "?"; }

    private static final int USE = 0, MINUS = 1, STAR = 2, MENU = 3, LOCK = 4, JUMP = 5, ATTACK = 6, ABILITY = 7, TRANSFORM = 8, DODGE = 9, RUN = 10, PADKEY = 11, ABILITY2 = 12, KEYS = 13, EDIT = 14;
    private static final class Btn {
        final String label; final int icon, bind0; final float px, py, pr;      // place in the 1088 x 540 design
        int bind; float cx, cy, r; Shader glass, wheel; Path gloss;              // round ones
        final RectF box = new RectF(); Path shape;                               // the gamepad's
        Btn(String label, int icon, int bind, float px, float py, float pr) { this.label = label; this.icon = icon; this.bind = bind0 = bind; this.px = px; this.py = py; this.pr = pr; }
    }
    private static Btn key(String l, int bind) { return new Btn(l, PADKEY, bind, 0, 0, 0); }

    private final Btn[] round = {
        new Btn("USE", USE, Y, 81, 109, 36), new Btn("", MINUS, BACK, 470, 40, 21), new Btn("", STAR, 0, 544, 40, 24), new Btn("", MENU, START, 618, 40, 21),
        new Btn("", KEYS, 0, 686, 40, 21), new Btn("", EDIT, 0, 754, 40, 21),
        new Btn("LOCK ON", LOCK, RS, 885, 74, 34), new Btn("JUMP", JUMP, A, 990, 174, 54), new Btn("ATTACK", ATTACK, X, 868, 264, 61),
        new Btn("ABILITY", ABILITY, LT, 1007, 295, 44), new Btn("ABILITY 2", ABILITY2, Y, 777, 190, 40),
        new Btn("TRANSFORM", TRANSFORM, RB, 765, 384, 59),
        new Btn("DODGE", DODGE, B, 900, 402, 46), new Btn("RUN", RUN, LS, 1005, 449, 53),
    };
    private final Btn[] pad = {
        key("A", A), key("B", B), key("X", X), key("Y", Y), key("LB", LB), key("RB", RB), key("LT", LT), key("RT", RT),
        key("L3", LS), key("R3", RS), key("", DPAD_UP), key("", DPAD_DOWN), key("", DPAD_LEFT), key("", DPAD_RIGHT),
    };
    private static final Btn MOVE = key("", 0), LOOK = key("", 0), NOTHING = key("", 0), TOGGLE = key("", 0);

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int GREEN = 0xFF41C41F, LINE = 0xFF7DFF3A, LIME = 0xFFE4FF5A, DARK = 0xFF052408, ICON = 0xFFE4E4E6;
    private final RectF toggle = new RectF(), tmp = new RectF();
    private final SharedPreferences prefs;
    private float u, k, reach;
    private boolean shown, full, hint;                          // hint: until the first drag, once per install
    private final SparseArray<Btn> owner = new SparseArray<>();

    /* the style, the size in percent, how well they are seen in percent */
    private PadLook look;
    private int size, seen;
    private float middle;                                        // left of it a button counts as a left one (SWITCH: blue, red)
    private static int next(int[] a, int v) { for (int i = 0; i < a.length; i++) if (a[i] == v) return a[(i + 1) % a.length]; return a[0]; }
    private static final int[] SIZES = { 100, 110, 120, 80, 90 }, SEEN = { 100, 80, 60, 45, 30 };

    /* moving buttons, choosing what they press, choosing the style */
    private boolean edit, dragged, styles;
    private Btn drag, pick;
    private float dragX, dragY;
    private final Runnable holdStar = () -> { release(); edit = true; styles = full = false; drag = pick = null; setAlpha(1f); invalidate(); };

    /** a stick that lies where the thumb came down */
    private final class Stick {
        float cx, cy, x, y; int id = -1; long t0; boolean moved, onBtn;
        void down(int pid, float px, float py, long t) { id = pid; cx = px; cy = py; x = y = 0; t0 = t; moved = onBtn = false; }
        void up() { id = -1; x = y = 0; }
        /** @return whether the values are new */
        boolean move(float px, float py, float reach) {
            float dx = px - cx, dy = py - cy, m = (float) Math.hypot(dx, dy), dead = reach * (onBtn ? 0.45f : 0.12f);
            float ox = x, oy = y;
            if (m > dead) moved = true;
            if (m <= dead) { x = y = 0; }
            else {
                if (m > reach) { cx += dx * (1 - reach / m); cy += dy * (1 - reach / m); }     // the middle follows the thumb
                float v = Math.min(1f, (m - dead) / (reach - dead));
                x = dx / m * v; y = -dy / m * v;
            }
            return ox != x || oy != y;
        }
    }
    private final Stick left = new Stick(), right = new Stick();

    private static boolean hasHardwareGamepad() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual()) continue;
            String nm = d.getName() != null ? d.getName().toLowerCase(java.util.Locale.ROOT) : "";
            if (nm.contains("fpc") || nm.contains("fingerprint") || nm.contains("uinput") || nm.contains("gpio"))
                continue;
            int src = d.getSources();
            if ((src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    || (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
                return true;
            }
        }
        return false;
    }

    public void hideForGamepad() {
        if (shown) {
            shown = false;
            release();
            invalidate();
        }
    }

    public PadView(Context c, String touchMode) {
        super(c);
        prefs = c.getSharedPreferences(Launcher.PREFS, Context.MODE_PRIVATE);
        hint = !prefs.getBoolean("pad_known", false);
        if ("on".equals(touchMode)) shown = true;
        else if ("off".equals(touchMode)) shown = false;
        else shown = !hasHardwareGamepad();
        look = PadLook.ALL[0];
        String chosen = prefs.getString("pad_look", "");
        for (PadLook l : PadLook.ALL) if (l.name.equals(chosen)) look = l;
        size = prefs.getInt("pad_size", 100); seen = prefs.getInt("pad_seen", 100);
        setAlpha(seen / 100f);
        for (Btn b : round) b.bind = prefs.getInt("pad_bind_" + b.icon, b.bind0);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeJoin(Paint.Join.ROUND); stroke.setStrokeCap(Paint.Cap.ROUND);
        Typeface bold = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER); text.setTypeface(bold);
        edge.setTextAlign(Paint.Align.CENTER); edge.setTypeface(bold);
        edge.setStyle(Paint.Style.STROKE); edge.setStrokeJoin(Paint.Join.ROUND);
    }

    /* ---- places ---- */
    private static void box(RectF r, float cx, float cy, float hw, float hh) { r.set(cx - hw, cy - hh, cx + hw, cy + hh); }
    /** the points of a shape, given as x, y, x, y, ... */
    private static Path poly(float... p) {
        Path a = new Path();
        a.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) a.lineTo(p[i], p[i + 1]);
        a.close();
        return a;
    }

    /** a round button's place: the player's, or the design's (measured from the nearer side of the screen) */
    private void place(Btn b, int w, int h) {
        b.r = b.pr * k * size / 100f;
        float x = b.px < 300 ? b.px * k : b.px > 760 ? w - (1088 - b.px) * k : w / 2f + (b.px - 544) * k;
        b.cx = prefs.getFloat("pad_x_" + b.icon, x / w) * w;
        b.cy = prefs.getFloat("pad_y_" + b.icon, b.py * k / h) * h;
        dress(b);
    }
    private void dress(Btn b) {
        b.glass = new LinearGradient(0, b.cy - b.r, 0, b.cy + b.r, new int[] { look.top, look.mid, look.low }, new float[] { 0f, 0.5f, 1f }, Shader.TileMode.CLAMP);
        b.wheel = look.kind != PadLook.RAINBOW ? null : new SweepGradient(b.cx, b.cy, new int[] { 0xFF2E6BFF, 0xFFB52BFF, 0xFFFF2D6B, 0xFFFF8A1F, 0xFFF5F02A, 0xFF35E04A, 0xFF22D3E8, 0xFF2E6BFF }, null);
        if (look.kind == PadLook.PLASMA) b.glass = new RadialGradient(b.cx, b.cy, b.r, new int[] { 0x1846FF2A, 0x2438E01C, 0x481C9A10, 0x8C0B4A08 }, new float[] { 0f, 0.5f, 0.8f, 1f }, Shader.TileMode.CLAMP);
        if (look.kind == PadLook.DOME) {                          // the four coloured ones
            int c = signColor(b.bind);
            if (c != 0) b.glass = new LinearGradient(0, b.cy - b.r, 0, b.cy + b.r, new int[] { mix(c, 0xFFFFFFFF, 0.35f), c, mix(c, 0xFF000000, 0.5f) }, new float[] { 0f, 0.45f, 1f }, Shader.TileMode.CLAMP);
        }
        Path g = new Path();
        float r = b.r * 0.9f;
        g.addArc(new RectF(b.cx - r, b.cy - r, b.cx + r, b.cy + r), 200, 140);
        g.quadTo(b.cx, b.cy - r * 0.45f, b.cx - r * 0.94f, b.cy - r * 0.342f);
        g.close();
        b.gloss = g;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        u = Math.min(w, h) / 12f;
        k = Math.min(w, h) / 540f;
        reach = u * 1.5f; middle = w / 2f;
        for (Btn b : round) place(b, w, h);
        float cx = w - u * 2.7f, cy = h - u * 3.2f, b = u * 0.8f, d = u * 1.34f;
        box(pad[0].box, cx, cy + d, b, b); box(pad[1].box, cx + d, cy, b, b);      // A, B
        box(pad[2].box, cx - d, cy, b, b); box(pad[3].box, cx, cy - d, b, b);      // X, Y
        float tw = u * 1.25f, th = u * 0.56f, ty = u * 3.6f;
        box(pad[6].box, u * 1.75f, ty, tw, th); box(pad[4].box, u * 4.45f, ty, tw, th);            // LT, LB
        box(pad[7].box, w - u * 1.75f, ty, tw, th); box(pad[5].box, w - u * 4.45f, ty, tw, th);    // RT, RB
        float sb = u * 0.5f;
        box(pad[8].box, u * 4.75f, u * 5.05f, sb, sb); box(pad[9].box, w - u * 4.75f, u * 5.05f, sb, sb);   // L3, R3
        float dx = u * 2.1f, dy = h - u * 6.05f, db = u * 0.52f, dd = u * 1.0f;
        box(pad[10].box, dx, dy - dd, db, db); box(pad[11].box, dx, dy + dd, db, db);
        box(pad[12].box, dx - dd, dy, db, db); box(pad[13].box, dx + dd, dy, db, db);
        box(toggle, w - u * 0.9f, u * 0.6f, u * 0.5f, u * 0.5f);
        for (int i = 0; i < 4; i++) { pad[i].cx = pad[i].box.centerX(); pad[i].cy = pad[i].box.centerY(); pad[i].r = b * 1.02f; dress(pad[i]); }
        for (int i = 0; i < pad.length; i++) {
            RectF r = pad[i].box;
            float x = r.centerX(), y = r.centerY(), a = r.width() / 2, e = r.height() / 2, c = e * 0.7f;
            Path s;
            if (i < 4) s = poly(x - a * 0.5f, y - e, x + a * 0.5f, y - e, x + a, y, x + a * 0.5f, y + e, x - a * 0.5f, y + e, x - a, y);
            else if (look.signs != PadLook.PICTURES && i != 8 && i != 9) { s = new Path(); float q = i < 8 ? e * 0.62f : e * 0.3f; s.addRoundRect(r, q, q, Path.Direction.CW); }
            else if (i == 4 || i == 6) s = poly(x - a, y - e, x + a - c, y - e, x + a, y, x + a - c, y + e, x - a, y + e);
            else if (i == 5 || i == 7) s = poly(x + a, y - e, x - a + c, y - e, x - a, y, x - a + c, y + e, x + a, y + e);
            else if (i == 10) s = poly(x, y - e, x + a, y, x + a, y + e, x - a, y + e, x - a, y);
            else if (i == 11) s = poly(x, y + e, x + a, y, x + a, y - e, x - a, y - e, x - a, y);
            else if (i == 12) s = poly(x - a, y, x, y - e, x + a, y - e, x + a, y + e, x, y + e);
            else if (i == 13) s = poly(x + a, y, x, y - e, x - a, y - e, x - a, y + e, x, y + e);
            else { s = new Path(); float q = Math.min(a, e); s.addRoundRect(r, q, q, Path.Direction.CW); }
            pad[i].shape = s;
        }
    }

    /** a new style or size */
    private void again() { onSizeChanged(getWidth(), getHeight(), 0, 0); }

    /* ---- drawing ---- */
    /** a word with a dark edge */
    private void word(Canvas cv, String s, float x, float y, float size, int color) {
        edge.setTextSize(size); edge.setColor(0xFF101010); edge.setAlpha(230); edge.setStrokeWidth(size * 0.24f);
        text.setTextSize(size); text.setColor(color);
        cv.drawText(s, x, y + size * 0.36f, edge);
        cv.drawText(s, x, y + size * 0.36f, text);
    }

    private float ix, iy, is;                                    // the picture's middle and size
    private void bone(Canvas cv, float w, float... p) {          // a thick bent line
        stroke.setStrokeWidth((w + 2 * grow) * is);
        Path a = new Path();
        a.moveTo(ix + p[0] * is, iy + p[1] * is);
        for (int i = 2; i < p.length; i += 2) a.lineTo(ix + p[i] * is, iy + p[i + 1] * is);
        cv.drawPath(a, stroke);
    }
    private void dot(Canvas cv, float x, float y, float r) { cv.drawCircle(ix + x * is, iy + y * is, (r + grow) * is, fill); }
    private void ring(Canvas cv, float x, float y, float r, float w) { stroke.setStrokeWidth((w + 2 * grow) * is); cv.drawCircle(ix + x * is, iy + y * is, r * is, stroke); }
    private void arc(Canvas cv, float x, float y, float r, float w, float from, float sweep) {
        stroke.setStrokeWidth((w + 2 * grow) * is);
        box(tmp, ix + x * is, iy + y * is, r * is, r * is);
        cv.drawArc(tmp, from, sweep, false, stroke);
    }
    private void slab(Canvas cv, float a, float b, float c, float d, float q) {
        cv.drawRoundRect(ix + (a - grow) * is, iy + (b - grow) * is, ix + (c + grow) * is, iy + (d + grow) * is, q * is, q * is, fill);
    }

    private int hole;                                            // the eyes and lines in a picture
    private float grow;                                          // the same picture, so much thicker (the outline under it)
    private void shape(Canvas cv, Path a) {
        cv.drawPath(a, fill);
        if (grow > 0) { stroke.setStrokeWidth(2 * grow * is); cv.drawPath(a, stroke); }
    }
    /** a bent blade: a point at both ends */
    private void blade(Canvas cv, float x0, float y0, float cx, float cy, float x1, float y1, float w) {
        float dx = x1 - x0, dy = y1 - y0, m = (float) Math.hypot(dx, dy), nx = -dy / m * w * 2, ny = dx / m * w * 2;
        Path a = new Path();
        a.moveTo(ix + x0 * is, iy + y0 * is);
        a.quadTo(ix + (cx + nx) * is, iy + (cy + ny) * is, ix + x1 * is, iy + y1 * is);
        a.quadTo(ix + (cx - nx) * is, iy + (cy - ny) * is, ix + x0 * is, iy + y0 * is);
        a.close();
        shape(cv, a);
    }

    /** TRANSFORM's own ring: a dial of green and black pieces, target marks inside */
    private void dial(Canvas cv, float x, float y, float r, float w, boolean down) {
        for (int i = 2; i > 0; i--) edge(cv, x, y, r * 0.8f, 0xFF62FF1E, 24, w * 5f * i);
        edge(cv, x, y, r * 0.9f, 0xFF090B0A, 235, w * 13f);
        for (int i = 0; i < 12; i++) {
            sweep(cv, x, y, r * 0.9f, 0xFF62FF1E, 60, w * 10f, i * 30 + 6, 18);
            sweep(cv, x, y, r * 0.9f, down ? 0xFFFFFFFF : i % 3 == 0 ? 0xFFB6FF5A : 0xFF49C81A, 255, w * 6.4f, i * 30 + 8, 14);
        }
        edge(cv, x, y, r * 0.99f, 0xFF3C4245, 255, w * 1.6f); edge(cv, x, y, r * 0.78f, 0xFF8CFF2E, 230, w * 1.8f);
        sweep(cv, x, y, r * 0.99f, 0xFFB9C2C4, 190, w * 1.6f, 205, 75);
        for (int i = 0; i < 4; i++) {
            double t = Math.toRadians(i * 90); float c = (float) Math.cos(t), s = (float) Math.sin(t);
            stroke.setColor(0xFFF4FFEA); stroke.setAlpha(235); stroke.setStrokeWidth(w * 5f);
            cv.drawLine(x + c * r * 0.66f, y + s * r * 0.66f, x + c * r * 0.75f, y + s * r * 0.75f, stroke);
        }
    }

    /** PLASMA: a white picture that shines green */
    private void emblem(Canvas cv, int icon, float cx, float cy, float r, boolean down) {
        for (int i = 5; i > 0; i--) { grow = 0.05f * i; picture(cv, icon, cx, cy, r, down ? 0x24FFFFFF : 0x206BFF1E); }
        grow = 0; picture(cv, icon, cx, cy, r, down ? 0xFF0A3A04 : 0xFFF4FFEA);
    }

    private void picture(Canvas cv, int icon, float cx, float cy, float r, int color) {
        ix = cx; iy = cy - r * 0.06f; is = r * (icon == TRANSFORM && look.kind == PadLook.PLASMA ? 0.5f : icon == ABILITY || icon == ABILITY2 || icon == TRANSFORM ? 0.62f : 0.59f);
        fill.setColor(color); stroke.setColor(color);
        hole = Color.alpha(color) < 255 ? color : Color.red(color) + Color.green(color) + Color.blue(color) < 300 ? 0xFFF4F4F4 : 0xFF14181C;
        switch (icon) {
        case RUN:                                                // a head that flies, its light behind it
            fillPoly(cv, 1.14f, 0f, -0.02f, 0.76f, 0.34f, 0f, -0.02f, -0.76f);
            blade(cv, 0.12f, 0f, -0.5f, 0f, -1.2f, 0f, 0.13f); blade(cv, -0.08f, -0.36f, -0.5f, -0.42f, -0.98f, -0.42f, 0.09f); blade(cv, -0.08f, 0.36f, -0.5f, 0.42f, -0.98f, 0.42f, 0.09f);
            break;
        case JUMP:
            fillPoly(cv, 0f, -1.14f, 0.8f, 0.04f, 0f, -0.36f, -0.8f, 0.04f);
            fillPoly(cv, 0f, -0.2f, 0.56f, 0.6f, 0f, 0.32f, -0.56f, 0.6f);
            blade(cv, 0f, 0.46f, 0f, 0.8f, 0f, 1.16f, 0.12f); blade(cv, 0.36f, 0.66f, 0.36f, 0.84f, 0.34f, 1.04f, 0.07f); blade(cv, -0.36f, 0.66f, -0.36f, 0.84f, -0.34f, 1.04f, 0.07f);
            break;
        case ATTACK:                                             // three cuts of a claw
            blade(cv, 0.2f, -1.06f, 0f, -0.1f, -0.92f, 0.66f, 0.15f);
            blade(cv, 0.68f, -0.98f, 0.42f, 0.16f, -0.5f, 1.02f, 0.2f);
            blade(cv, 1.06f, -0.6f, 0.82f, 0.34f, 0.06f, 1.08f, 0.14f);
            break;
        case ABILITY:                                            // a ball of energy that swirls together
            dot(cv, 0.2f, 0.24f, 0.36f);
            arc(cv, 0.12f, 0.16f, 0.62f, 0.13f, 150, 150);
            arc(cv, 0.12f, 0.16f, 0.62f, 0.13f, -10, 110);
            arc(cv, 0f, 0f, 0.95f, 0.12f, 185, 105);
            arc(cv, 0f, 0f, 0.95f, 0.12f, 20, 85);
            dot(cv, -0.5f, -0.42f, 0.13f); dot(cv, 0.62f, -0.62f, 0.13f); dot(cv, -0.62f, 0.62f, 0.13f); dot(cv, 0.02f, -0.72f, 0.09f);
            break;
        case ABILITY2:                                           // a bolt in a ring
            fillPoly(cv, 0.28f, -0.92f, -0.5f, 0.14f, -0.04f, 0.14f, -0.26f, 0.98f, 0.54f, -0.18f, 0.08f, -0.18f);
            arc(cv, 0f, 0f, 0.98f, 0.12f, 130, 110); arc(cv, 0f, 0f, 0.98f, 0.12f, -50, 110);
            break;
        case TRANSFORM: {                                        // DNA: two strands that wind around each other, leaning
            final float co = 0.8f, si = 0.6f;                    // (leaning)
            Path a = new Path(), b = new Path();
            for (int i = 0; i <= 36; i++) {
                float t = i / 36f, x = 0.4f * (float) Math.sin((t - 0.5) * Math.PI * 3), y = -1.16f + 2.32f * t;
                float x1 = co * x - si * y, y1 = si * x + co * y, x2 = -co * x - si * y, y2 = -si * x + co * y;
                if (i == 0) { a.moveTo(ix + x1 * is, iy + y1 * is); b.moveTo(ix + x2 * is, iy + y2 * is); }
                else { a.lineTo(ix + x1 * is, iy + y1 * is); b.lineTo(ix + x2 * is, iy + y2 * is); }
            }
            stroke.setStrokeWidth((0.17f + 2 * grow) * is); cv.drawPath(a, stroke); cv.drawPath(b, stroke);
            for (float y : new float[] { -1.06f, -0.5f, -0.28f, 0.28f, 0.5f, 1.06f }) {
                float x = 0.4f * (float) Math.abs(Math.sin(y / 2.32 * Math.PI * 3));
                bone(cv, 0.1f, -co * x - si * y, -si * x + co * y, co * x - si * y, si * x + co * y);
            }
            break;
        }
        case DODGE:                                              // it was here, now it is there
            blade(cv, -0.82f, -0.5f, -0.44f, 0f, -0.82f, 0.5f, 0.1f);
            blade(cv, -0.4f, -0.78f, 0.16f, 0f, -0.4f, 0.78f, 0.18f);
            blade(cv, 0.12f, -1.06f, 1.06f, 0f, 0.12f, 1.06f, 0.34f);
            break;
        case USE:
            ring(cv, -0.56f, -0.72f, 0.3f, 0.09f);
            bone(cv, 0.25f, -0.54f, -0.66f, -0.06f, 0.24f);
            bone(cv, 0.23f, 0.06f, -0.16f, 0.2f, 0.2f); bone(cv, 0.23f, 0.34f, -0.3f, 0.46f, 0.2f); bone(cv, 0.23f, 0.62f, -0.36f, 0.76f, 0.2f);
            bone(cv, 0.6f, 0.22f, 0.42f, 0.56f, 0.4f); bone(cv, 0.5f, 0.3f, 0.7f, 0.56f, 0.6f);
            bone(cv, 0.24f, -0.44f, 0.5f, 0.1f, 0.74f);
            break;
        case LOCK:
            iy = cy; ring(cv, 0, 0, 0.66f, 0.19f); ring(cv, 0, 0, 0.24f, 0.16f);
            bone(cv, 0.19f, 0f, -0.66f, 0f, -0.92f); bone(cv, 0.19f, 0f, 0.66f, 0f, 0.92f);
            bone(cv, 0.19f, -0.66f, 0f, -0.92f, 0f); bone(cv, 0.19f, 0.66f, 0f, 0.92f, 0f);
            break;
        case MINUS: iy = cy; bone(cv, 0.24f, -0.7f, 0f, 0.7f, 0f); break;
        case MENU: iy = cy; for (int i = -1; i < 2; i++) bone(cv, 0.2f, -0.78f, i * 0.58f, 0.78f, i * 0.58f); break;
        case KEYS: {                                             // a keyboard
            iy = cy; stroke.setStrokeWidth(0.14f * is);
            cv.drawRoundRect(ix - 0.98f * is, iy - 0.66f * is, ix + 0.98f * is, iy + 0.66f * is, 0.2f * is, 0.2f * is, stroke);
            for (int i = 0; i < 4; i++) { dot(cv, -0.6f + i * 0.4f, -0.28f, 0.1f); dot(cv, -0.6f + i * 0.4f, 0.04f, 0.1f); }
            bone(cv, 0.15f, -0.4f, 0.36f, 0.4f, 0.36f);
            break;
        }
        case EDIT:                                               // a pencil
            iy = cy; bone(cv, 0.42f, 0.42f, -0.42f, -0.3f, 0.3f);
            fillPoly(cv, -0.8f, 0.8f, -0.62f, 0.14f, -0.14f, 0.62f);
            break;
        case STAR: {
            float[] p = new float[20];
            iy = cy;
            for (int i = 0; i < 10; i++) {
                double t = -Math.PI / 2 + i * Math.PI / 5;
                float q = i % 2 == 0 ? 0.78f : 0.36f;
                p[2 * i] = q * (float) Math.cos(t); p[2 * i + 1] = q * (float) Math.sin(t);
            }
            fillPoly(cv, p);
            break;
        }
        }
    }
    private void fillPoly(Canvas cv, float... p) {
        float[] q = new float[p.length];
        for (int i = 0; i < p.length; i++) q[i] = (i % 2 == 0 ? ix : iy) + p[i] * is;
        shape(cv, poly(q));
    }

    /* ---- the styles ---- */
    private static int mix(int a, int b, float t) {
        return Color.argb(Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t), Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t), Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }
    /** the colour of A, B, X, Y (or their shapes) in this style; 0 for every other button */
    private int signColor(int bind) {
        int i = bind == A ? 0 : bind == B ? 1 : bind == X ? 2 : bind == Y ? 3 : -1;
        if (i < 0) return 0;
        if (look.kind == PadLook.FACET || look.signs == PadLook.NINTENDO) return look.icon;
        if (look.signs == PadLook.SHAPES) return new int[] { 0xFF86A8E8, 0xFFF0605A, 0xFFD98BC4, 0xFF3FD6A6 }[i];
        return new int[] { 0xFF4FA62A, 0xFFD0342A, 0xFF2A66C8, 0xFFE9A914 }[i];
    }
    /** an own colour for each action (NEON, COMIC) */
    private static int ownColor(Btn b) {
        switch (b.icon) {
        case USE: return 0xFF35C9FF; case LOCK: return 0xFFFF4D6D; case JUMP: return 0xFF3DE06A; case ATTACK: return 0xFFFF5A2B;
        case ABILITY: return 0xFFB65CFF; case ABILITY2: return 0xFFFFC42B; case TRANSFORM: return 0xFF7BE52B; case DODGE: return 0xFF2BA8FF; case RUN: return 0xFFFF8A2B;
        case PADKEY: return b.bind == A ? 0xFF3DE06A : b.bind == B ? 0xFFFF4D4D : b.bind == X ? 0xFF3D9BFF : 0xFFFFC42B;
        default: return 0xFF8FA0B8;
        }
    }
    private String signName(int bind) {
        String n = bindName(bind);
        if (look.signs == PadLook.SHAPES) return bind == LB ? "L1" : bind == RB ? "R1" : bind == LT ? "L2" : bind == RT ? "R2" : n;
        if (look.signs == PadLook.NINTENDO)                      // the same place on the gamepad: A is below on an Xbox one, B on this one
            return bind == A ? "B" : bind == B ? "A" : bind == X ? "Y" : bind == Y ? "X" : bind == LB ? "L" : bind == RB ? "R" : bind == LT ? "ZL" : bind == RT ? "ZR" : n;
        return n;
    }
    /** the letter or the shape of the gamepad button */
    private void sign(Canvas cv, int bind, float cx, float cy, float r, int color) {
        ix = cx; iy = cy; is = r;
        fill.setColor(color); stroke.setColor(color);
        if (look.signs == PadLook.SHAPES && (bind == A || bind == B || bind == X || bind == Y)) {
            stroke.setStrokeWidth(0.11f * r);
            if (bind == A) { bone(cv, 0.11f, -0.4f, -0.4f, 0.4f, 0.4f); bone(cv, 0.11f, -0.4f, 0.4f, 0.4f, -0.4f); }
            else if (bind == B) cv.drawCircle(cx, cy, r * 0.46f, stroke);
            else if (bind == X) cv.drawRect(cx - r * 0.4f, cy - r * 0.4f, cx + r * 0.4f, cy + r * 0.4f, stroke);
            else cv.drawPath(poly(cx, cy - r * 0.52f, cx + r * 0.5f, cy + r * 0.34f, cx - r * 0.5f, cy + r * 0.34f), stroke);
            return;
        }
        if (bind >= DPAD_UP && bind <= DPAD_RIGHT) {              // an arrow
            float dx = bind == DPAD_LEFT ? -1 : bind == DPAD_RIGHT ? 1 : 0, dy = bind == DPAD_UP ? -1 : bind == DPAD_DOWN ? 1 : 0;
            fillPoly(cv, dx * 0.5f, dy * 0.5f, -dx * 0.32f + dy * 0.5f, -dy * 0.32f + dx * 0.5f, -dx * 0.32f - dy * 0.5f, -dy * 0.32f - dx * 0.5f);
            return;
        }
        String n = signName(bind);
        float q = n.length() == 1 ? r * 1.06f : n.length() == 2 ? r * 0.86f : r * 1.9f / n.length();
        text.setTextSize(q); text.setColor(color);
        cv.drawText(n, cx, cy + q * 0.36f, text);
    }
    private static Path sides(float cx, float cy, float r, int n, float turn) {
        float[] p = new float[2 * n];
        for (int i = 0; i < n; i++) { double t = Math.toRadians(turn + 360.0 * i / n); p[2 * i] = cx + r * (float) Math.cos(t); p[2 * i + 1] = cy + r * (float) Math.sin(t); }
        return poly(p);
    }
    private void edge(Canvas cv, float cx, float cy, float r, int color, int alpha, float w) {
        stroke.setColor(color); stroke.setAlpha(alpha); stroke.setStrokeWidth(w);
        cv.drawCircle(cx, cy, r, stroke);
    }
    private void sweep(Canvas cv, float cx, float cy, float r, int color, int alpha, float w, float from, float len) {
        stroke.setColor(color); stroke.setAlpha(alpha); stroke.setStrokeWidth(w);
        box(tmp, cx, cy, r, r); cv.drawArc(tmp, from, len, false, stroke);
    }

    /** the button without its picture */
    private void face(Canvas cv, Btn b, boolean down) {
        float x = b.cx, y = b.cy, r = b.r, w = b.r / 50f;         // (w: a thin line for this size)
        boolean small = b.label.isEmpty();
        PadLook l = look;
        if (l.kind == PadLook.CLEAR) { if (down) { fill.setColor(0x50FFFFFF); cv.drawCircle(x, y, r, fill); } return; }
        if (l.kind == PadLook.COMIC) {
            int c = ownColor(b);
            fill.setColor(0xFF111111); cv.drawCircle(x + w * 3.5f, y + w * 4.5f, r * 0.98f, fill);
            fill.setColor(down ? 0xFFFFFFFF : c); cv.drawCircle(x, y, r * 0.95f, fill);
            fill.setColor(0x40000000);                           // dots like in print, in the lower half
            for (int i = -3; i <= 3; i++) for (int j = 1; j <= 3; j++) { float px = i * 0.24f + (j % 2) * 0.12f, py = j * 0.22f; if (px * px + py * py < 0.62f) cv.drawCircle(x + px * r, y + py * r, r * 0.055f, fill); }
            edge(cv, x, y, r * 0.95f, 0xFF111111, 255, w * 5f);
            sweep(cv, x, y, r * 0.78f, 0xFFFFFFFF, 220, w * 4f, 200, 50);
            return;
        }
        Path hex = l.kind == PadLook.CUT ? sides(x, y, r, 6, -90) : null;
        fill.setColor(0xFFFFFFFF); fill.setShader(b.glass);
        if (hex != null) cv.drawPath(hex, fill); else cv.drawCircle(x, y, r * 0.96f, fill);
        fill.setShader(null);
        if (down) {
            fill.setColor(l.kind == PadLook.GLOW ? ownColor(b) : l.press); fill.setAlpha(l.kind == PadLook.GLASS ? 90 : 120);
            if (hex != null) cv.drawPath(hex, fill); else cv.drawCircle(x, y, r * 0.96f, fill);
        }
        switch (l.kind) {
        case PadLook.GLASS:
            if (!down) { fill.setColor(0xFFFFFFFF); fill.setAlpha(26); cv.drawPath(b.gloss, fill); }
            edge(cv, x, y, r * 0.97f, small ? GREEN : 0xFFD8D8DC, small ? 230 : 160, k * (small ? 1.6f : 1.2f));
            if (small) break;
            sweep(cv, x, y, r * 0.97f, down ? LIME : GREEN, 255, k * 5f, 152, 236);
            sweep(cv, x, y, r * 0.97f, 0xFFB6F59A, 170, k * 1.3f, 152, 236);
            sweep(cv, x, y - r * 0.32f, r * 1.12f, 0xFFD8D8DC, 120, k * 1.8f, 62, 56);
            break;
        case PadLook.PLASMA:                                     // clear glass in black metal with cuts of light
            fill.setColor(0xFFFFFFFF); fill.setAlpha(down ? 60 : 44); cv.drawPath(b.gloss, fill);      // the light on the glass
            ix = x; iy = y; is = r; grow = 0; fill.setColor(0x60FFFFFF); blade(cv, -0.5f, 0.58f, 0f, 0.86f, 0.5f, 0.58f, 0.035f);
            if (b.icon == TRANSFORM) { dial(cv, x, y, r, w, down); break; }
            for (int i = 3; i > 0; i--) edge(cv, x, y, r * 0.86f, 0xFF62FF1E, 18, w * 5f * i);
            edge(cv, x, y, r * 0.95f, 0xFF0B0D0E, 255, w * 9f); edge(cv, x, y, r * 0.99f, 0xFF3C4245, 255, w * 1.6f); edge(cv, x, y, r * 0.87f, 0xFF2A3032, 255, w * 1.4f);
            sweep(cv, x, y, r * 0.98f, 0xFFB9C2C4, 190, w * 1.6f, 205, 75);
            for (int i = 0; i < 3; i++) {
                float f = -90 + i * 120;
                sweep(cv, x, y, r * 0.93f, 0xFF62FF1E, 70, w * 8f, f - 24, 48);
                sweep(cv, x, y, r * 0.93f, down ? 0xFFFFFFFF : 0xFF8CFF2E, 255, w * 2.6f, f - 22, 44);
            }
            break;
        case PadLook.GLOW: {
            int c = ownColor(b);
            for (int i = 4; i > 0; i--) edge(cv, x, y, r * 0.93f, c, down ? 60 : 34, w * (2 + 4.5f * i));
            edge(cv, x, y, r * 0.93f, c, 255, w * 3.4f); edge(cv, x, y, r * 0.93f, 0xFFFFFFFF, 210, w * 1.1f);
            break;
        }
        case PadLook.FLAT: edge(cv, x, y, r * 0.95f, l.rim, 215, w * 2.2f); break;
        case PadLook.METAL:
            edge(cv, x, y, r * 0.93f, 0xFF6B4A0C, 255, w * 8f); edge(cv, x, y, r * 0.93f, l.rim, 255, w * 5.5f);
            sweep(cv, x, y, r * 0.93f, l.shine, 255, w * 2.4f, 195, 95); sweep(cv, x, y, r * 0.93f, l.shine, 170, w * 2f, 30, 45);
            edge(cv, x, y, r * 0.8f, l.rim, 150, w * 1.2f);
            break;
        case PadLook.FIRE:
            for (int i = 0; i < 9; i++) {                        // flames on the upper edge
                double t = Math.toRadians(-162 + i * 18); float h = i % 2 == 0 ? 1.2f : 1.09f, c = (float) Math.cos(t), s = (float) Math.sin(t);
                float c1 = (float) Math.cos(t - 0.16), s1 = (float) Math.sin(t - 0.16), c2 = (float) Math.cos(t + 0.16), s2 = (float) Math.sin(t + 0.16);
                fill.setColor(i % 2 == 0 ? 0xFFFF6A13 : 0xFFFFB52B);
                cv.drawPath(poly(x + c1 * r * 0.92f, y + s1 * r * 0.92f, x + c * r * h, y + s * r * h, x + c2 * r * 0.92f, y + s2 * r * 0.92f), fill);
            }
            edge(cv, x, y, r * 0.94f, 0xFF5A1002, 255, w * 6f); edge(cv, x, y, r * 0.94f, l.rim, 255, w * 3.4f); sweep(cv, x, y, r * 0.94f, l.shine, 255, w * 1.6f, 20, 140);
            break;
        case PadLook.CUT:
            stroke.setColor(0xFFFFFFFF); stroke.setAlpha(70); stroke.setStrokeWidth(w * 1.4f);
            for (int i = 0; i < 6; i++) { double t = Math.toRadians(-90 + 60 * i); cv.drawLine(x + (float) Math.cos(t) * r * 0.7f, y + (float) Math.sin(t) * r * 0.7f, x + (float) Math.cos(t) * r, y + (float) Math.sin(t) * r, stroke); }
            cv.drawPath(sides(x, y, r * 0.7f, 6, -90), stroke);
            stroke.setColor(l.rim); stroke.setAlpha(255); stroke.setStrokeWidth(w * 3f); cv.drawPath(hex, stroke);
            break;
        case PadLook.GEAR:
            for (int i = 0; i < 8; i++) sweep(cv, x, y, r * 0.95f, i % 2 == 0 ? l.rim : l.shine, 255, w * 6f, i * 45 + 5, 35);
            for (int i = 0; i < 24; i++) { double t = Math.toRadians(i * 15); float c = (float) Math.cos(t), s = (float) Math.sin(t); stroke.setColor(l.rim); stroke.setAlpha(i % 3 == 0 ? 200 : 90); stroke.setStrokeWidth(w * 1.4f); cv.drawLine(x + c * r * 0.78f, y + s * r * 0.78f, x + c * r * 0.85f, y + s * r * 0.85f, stroke); }
            break;
        case PadLook.DARK:
            for (int i = 3; i > 0; i--) edge(cv, x, y, r * 0.95f, l.rim, 30, w * (3 + 5f * i));
            sweep(cv, x, y, r * 0.95f, l.rim, 255, w * 3.6f, -60, 150); sweep(cv, x, y, r * 0.95f, l.rim, 255, w * 3.6f, 120, 150); sweep(cv, x, y, r * 0.95f, l.shine, 230, w * 1.2f, -60, 150); sweep(cv, x, y, r * 0.95f, l.shine, 230, w * 1.2f, 120, 150);
            break;
        case PadLook.DOME:
            fill.setColor(0xFFFFFFFF); fill.setAlpha(down ? 25 : 60); cv.drawPath(b.gloss, fill);
            edge(cv, x, y, r * 0.96f, l.rim, 255, w * 5f); sweep(cv, x, y, r * 0.99f, l.shine, 150, w * 1.4f, 200, 140);
            break;
        case PadLook.DISC:
            fill.setColor(0xFFFFFFFF); fill.setAlpha(down ? 10 : 24); cv.drawPath(b.gloss, fill);
            edge(cv, x, y, r * 0.96f, 0xFF08090B, 255, w * 5f); edge(cv, x, y, r * 0.99f, l.rim, 255, w * 1.8f); sweep(cv, x, y, r * 0.88f, l.shine, 110, w * 1.4f, 215, 110);
            break;
        case PadLook.SOLID:
            edge(cv, x, y, r * 0.95f, x < middle ? l.rim : l.shine, 255, w * (small ? 4f : 5f));
            break;
        case PadLook.RAINBOW:
            fill.setColor(0xFFFFFFFF); fill.setAlpha(down ? 10 : 38); cv.drawPath(b.gloss, fill);
            stroke.setColor(0xFFFFFFFF); stroke.setShader(b.wheel);
            for (int i = 2; i > 0; i--) { stroke.setAlpha(45); stroke.setStrokeWidth(w * (3 + 5f * i)); cv.drawCircle(x, y, r * 0.95f, stroke); }
            stroke.setAlpha(255); stroke.setStrokeWidth(w * 3.4f); cv.drawCircle(x, y, r * 0.95f, stroke);
            stroke.setShader(null);
            break;
        case PadLook.FACET:
            stroke.setColor(0xFFFFFFFF); stroke.setAlpha(38); stroke.setStrokeWidth(w * 1.6f);
            for (int i = 0; i < 8; i++) { double t = Math.toRadians(22.5 + 45 * i); cv.drawLine(x + (float) Math.cos(t) * r * 0.72f, y + (float) Math.sin(t) * r * 0.72f, x + (float) Math.cos(t) * r * 0.92f, y + (float) Math.sin(t) * r * 0.92f, stroke); }
            cv.drawPath(sides(x, y, r * 0.72f, 8, 22.5f), stroke);
            edge(cv, x, y, r * 0.96f, 0xFF0A0A0C, 255, w * 4f);
            sweep(cv, x, y, r * 0.96f, l.rim, 255, w * 5f, 25, 130); sweep(cv, x, y, r * 0.96f, l.shine, 230, w * 1.6f, 25, 130);
            break;
        }
    }

    private void drawRound(Canvas cv, Btn b, boolean down) {
        face(cv, b, down);
        boolean small = b.label.isEmpty();
        int c = b.icon == STAR ? (full || edit ? LIME : look.kind == PadLook.GLASS || look.kind == PadLook.PLASMA ? 0xFF7DFF3A : 0xFFFFD84A) : down ? (look.kind == PadLook.COMIC || look.kind == PadLook.FLAT || look.kind == PadLook.CUT ? 0xFF111111 : Color.WHITE) : look.icon;
        if (b.icon == PADKEY || (look.signs != PadLook.PICTURES && !small)) {
            int s = signColor(b.bind);
            boolean dome = look.kind == PadLook.DOME;
            sign(cv, b.bind, b.cx, b.cy, b.r, dome || s == 0 || down ? c : look.signs == PadLook.PICTURES ? look.icon : s);
        } else {
            if (look.kind == PadLook.CLEAR) picture(cv, b.icon, b.cx + b.r * 0.03f, b.cy + b.r * 0.04f, b.r * 1.12f, 0xB0000000);     // (a shadow: seen on white too)
            if (look.kind == PadLook.PLASMA && !small) emblem(cv, b.icon, b.cx, b.cy, b.r, down);
            else picture(cv, b.icon, b.cx, b.cy, look.kind == PadLook.CLEAR ? b.r * 1.12f : look.kind == PadLook.CUT || look.kind == PadLook.GEAR ? b.r * 0.86f : b.r, c);
        }
        if (b.icon == PADKEY) return;
        if (edit && !styles && b.icon != STAR && b.icon != KEYS && b.icon != EDIT) word(cv, (small ? "" : b.label + ": ") + signName(b.bind), b.cx, b.cy + b.r * 1.26f, k * 12f, LINE);
        else if (b.icon == EDIT) word(cv, "CUSTOMIZE", b.cx, b.cy + b.r * 1.4f, k * 9.5f, 0xFFF2F2F2);
        else if (!small) word(cv, b.label, b.cx, b.cy + b.r * 1.26f, k * Math.max(9.5f, b.r / k * 0.25f), 0xFFF2F2F2);
    }

    /** under the arrows of a console style */
    private void plate(Canvas cv) {
        float x = pad[10].box.centerX(), y = pad[12].box.centerY(), r = u * 1.72f;
        boolean silver = look.kind == PadLook.RAINBOW || look.kind == PadLook.DOME;
        fill.setColor(0xFFFFFFFF);
        fill.setShader(new LinearGradient(0, y - r, 0, y + r, silver ? new int[] { 0xD2D8DCE2, 0xD28A8F97, 0xD2B9BEC6 } : new int[] { look.top, look.mid, look.low }, new float[] { 0f, 0.55f, 1f }, Shader.TileMode.CLAMP));
        cv.drawCircle(x, y, r, fill);
        fill.setShader(null);
        edge(cv, x, y, r, silver ? 0xFF2A2D32 : look.rim, 230, u * 0.05f);
    }

    private void drawPadKey(Canvas cv, int i, Btn b, boolean down) {
        if (look.kind != PadLook.GLASS) {
            if (i < 4) { drawRound(cv, b, down); return; }
            boolean plain = look.kind == PadLook.CLEAR || look.kind == PadLook.COMIC;
            int rim = look.kind == PadLook.GLOW ? 0xFF35C9FF : look.kind == PadLook.CLEAR ? 0xFFFFFFFF : look.kind == PadLook.SOLID && b.box.centerX() > getWidth() / 2f ? look.shine : look.kind == PadLook.DOME ? look.shine : look.rim;
            fill.setColor(down ? look.press | 0xFF000000 : plain ? 0x70000000 : look.mid); if (down) fill.setAlpha(190);
            cv.drawPath(b.shape, fill);
            stroke.setColor(rim); stroke.setAlpha(230); stroke.setStrokeWidth(u * 0.05f);
            cv.drawPath(b.shape, stroke);
            RectF q = b.box;
            sign(cv, b.bind, q.centerX() + (look.signs != PadLook.PICTURES ? 0 : i == 4 || i == 6 ? -u * 0.14f : i == 5 || i == 7 ? u * 0.14f : 0), q.centerY(), Math.min(q.width(), q.height()) * (i < 8 ? 0.56f : i < 10 ? 0.5f : 0.42f), down ? 0xFF111111 : look.kind == PadLook.COMIC ? 0xFFFFFFFF : look.icon);
            return;
        }
        fill.setColor(down ? LIME : DARK); fill.setAlpha(down ? 200 : 80);
        cv.drawPath(b.shape, fill);
        stroke.setColor(down ? Color.WHITE : LINE); stroke.setAlpha(down ? 255 : 170); stroke.setStrokeWidth(u * 0.045f);
        cv.drawPath(b.shape, stroke);
        if (b.label.isEmpty()) return;
        float size = i < 4 ? u * 0.8f : i < 8 ? u * 0.56f : u * 0.42f, off = i == 4 || i == 6 ? -u * 0.14f : i == 5 || i == 7 ? u * 0.14f : 0;
        text.setTextSize(size);
        text.setColor(down ? DARK : i == 0 ? 0xFF8CFF6A : i == 1 ? 0xFFFF7A6A : i == 2 ? 0xFF7ACBFF : i == 3 ? 0xFFFFE45A : Color.WHITE);
        cv.drawText(b.label, b.box.centerX() + off, b.box.centerY() + size * 0.36f, text);
    }

    /* ---- choosing the style ---- */
    private static final int STYLE_COLS = 5;
    private void styleBox(int i, RectF r) {
        float cw = Math.min(getWidth() * 0.96f / STYLE_COLS, u * 4.6f), ch = u * 2.75f, x0 = getWidth() / 2f - cw * STYLE_COLS / 2, y0 = u * 1.55f;
        r.set(x0 + (i % STYLE_COLS) * cw + u * 0.1f, y0 + (i / STYLE_COLS) * ch + u * 0.1f, x0 + (i % STYLE_COLS + 1) * cw - u * 0.1f, y0 + (i / STYLE_COLS + 1) * ch - u * 0.1f);
    }
    private void drawStyles(Canvas cv) {
        word(cv, "Choose the style of the buttons", getWidth() / 2f, u * 0.85f, u * 0.55f, Color.WHITE);
        PadLook mine = look;
        RectF r = new RectF();
        for (int i = 0; i < PadLook.ALL.length; i++) {
            look = PadLook.ALL[i];
            styleBox(i, r); middle = r.centerX();
            fill.setColor(look == mine ? 0xFF1E4A12 : 0xFF1B2026);
            cv.drawRoundRect(r.left, r.top, r.right, r.bottom, u * 0.2f, u * 0.2f, fill);
            stroke.setColor(look == mine ? LINE : 0xFF3A424C); stroke.setStrokeWidth(u * (look == mine ? 0.08f : 0.04f));
            cv.drawRoundRect(r.left, r.top, r.right, r.bottom, u * 0.2f, u * 0.2f, stroke);
            boolean signs = look.signs != PadLook.PICTURES;
            for (int j = 0; j < 4; j++) {
                Btn t = signs ? key("A", new int[] { Y, B, A, X }[j]) : new Btn(" ", new int[] { ATTACK, JUMP, ABILITY2, TRANSFORM }[j], A, 0, 0, 0);
                t.r = Math.min(u * 0.47f, r.width() / 9.4f); t.cx = r.centerX() + (j - 1.5f) * r.width() * 0.235f; t.cy = r.top + u * 1f;
                dress(t); face(cv, t, false);
                if (signs) sign(cv, t.bind, t.cx, t.cy, t.r, look.kind == PadLook.DOME ? look.icon : signColor(t.bind));
                else if (look.kind == PadLook.PLASMA) emblem(cv, t.icon, t.cx, t.cy, t.r, false);
                else picture(cv, t.icon, t.cx, t.cy, look.kind == PadLook.CUT || look.kind == PadLook.GEAR ? t.r * 0.86f : t.r, look.icon);
            }
            text.setTextSize(u * 0.42f); text.setColor(look == mine ? LINE : Color.WHITE);
            cv.drawText(look.name, r.centerX(), r.bottom - u * 0.32f, text);
        }
        look = mine; middle = getWidth() / 2f;
    }

    private boolean isDown(Btn b) { for (int i = 0; i < owner.size(); i++) if (owner.valueAt(i) == b) return true; return false; }

    @Override protected void onDraw(Canvas cv) {
        if (edit) { drawEdit(cv); return; }
        /* show / hide: a small gamepad outline */
        stroke.setColor(LINE); stroke.setAlpha(shown ? 90 : 170); stroke.setStrokeWidth(u * 0.05f);
        float tx = toggle.centerX(), ty = toggle.centerY();
        cv.drawRoundRect(tx - u * 0.36f, ty - u * 0.2f, tx + u * 0.36f, ty + u * 0.2f, u * 0.17f, u * 0.17f, stroke);
        cv.drawLine(tx - u * 0.24f, ty, tx - u * 0.08f, ty, stroke);
        cv.drawLine(tx - u * 0.16f, ty - u * 0.08f, tx - u * 0.16f, ty + u * 0.08f, stroke);
        cv.drawCircle(tx + u * 0.17f, ty, u * 0.04f, stroke);
        if (!shown) return;
        if (hint) {
            word(cv, "Drag here to move", getWidth() * 0.3f, getHeight() * 0.46f, u * 0.46f, LINE);
            word(cv, "Drag here to look", getWidth() * 0.575f, getHeight() * 0.46f, u * 0.46f, LINE);
            word(cv, "Star: all buttons.  Pencil: style, size, move and change buttons", getWidth() * 0.5f, u * 1.95f, u * 0.32f, LINE);
        }
        for (Btn b : round) if (!full || b.label.isEmpty()) drawRound(cv, b, isDown(b));
        if (full && look.signs != PadLook.PICTURES) plate(cv);
        if (full) for (int i = 0; i < pad.length; i++) drawPadKey(cv, i, pad[i], isDown(pad[i]));
    }

    /* ---- moving buttons, choosing what they press ---- */
    private static final int COLS = 9;
    private float cell() { return Math.min(getWidth() / 10.5f, getHeight() / 6f); }
    private void cellBox(int i, RectF r) {
        float c = cell(), x0 = getWidth() / 2f - c * COLS / 2, y0 = getHeight() * 0.26f, row = c * 0.86f;
        r.set(x0 + (i % COLS) * c + c * 0.06f, y0 + (i / COLS) * row + c * 0.05f, x0 + (i % COLS + 1) * c - c * 0.06f, y0 + (i / COLS + 1) * row - c * 0.05f);
    }
    /** 0 RESET, 1 STYLE, 2 SIZE, 3 SEEN, 4 DONE */
    private void chipBox(int i, RectF r) { box(r, getWidth() / 2f + (i - 2) * 3.3f * u, getHeight() - u * 0.62f, u * 1.55f, u * 0.48f); }
    private void chip(Canvas cv, RectF r, String s, float size, boolean on) {
        fill.setColor(on ? 0xFF2E7D16 : 0xFF14181C);
        cv.drawRoundRect(r.left, r.top, r.right, r.bottom, u * 0.16f, u * 0.16f, fill);
        stroke.setColor(GREEN); stroke.setStrokeWidth(k * 1.6f);
        cv.drawRoundRect(r.left, r.top, r.right, r.bottom, u * 0.16f, u * 0.16f, stroke);
        text.setTextSize(size); text.setColor(Color.WHITE);
        cv.drawText(s, r.centerX(), r.centerY() + size * 0.36f, text);
    }
    private void drawEdit(Canvas cv) {
        fill.setColor(0xFF000000); fill.setAlpha(pick != null ? 215 : 120);
        cv.drawRect(0, 0, getWidth(), getHeight(), fill);
        if (pick != null) {
            String n = pick.icon == MINUS ? "The minus button" : pick.icon == MENU ? "The menu button" : pick.label;
            word(cv, n + " presses:", getWidth() / 2f, getHeight() * 0.13f, u * 0.6f, Color.WHITE);
            word(cv, "first 16: gamepad buttons, the others: keyboard keys", getWidth() / 2f, getHeight() * 0.2f, u * 0.34f, LINE);
            for (int i = 0; i < BINDS.length; i++) { cellBox(i, tmp); chip(cv, tmp, BIND_NAMES[i], u * 0.4f, BINDS[i] == pick.bind); }
            return;
        }
        if (styles) { fill.setColor(0xFF000000); fill.setAlpha(150); cv.drawRect(0, 0, getWidth(), getHeight(), fill); drawStyles(cv); chipBox(4, tmp); chip(cv, tmp, "DONE", u * 0.44f, true); return; }
        int whole = cv.saveLayerAlpha(0, 0, getWidth(), getHeight(), seen * 255 / 100);
        for (Btn b : round) drawRound(cv, b, b == drag);
        cv.restoreToCount(whole);
        word(cv, "Drag a button to move it", getWidth() * 0.33f, getHeight() * 0.44f, u * 0.46f, Color.WHITE);
        word(cv, "Tap a button to choose what it presses", getWidth() * 0.33f, getHeight() * 0.52f, u * 0.46f, Color.WHITE);
        String[] chips = { "RESET", "STYLE", "SIZE " + size, "VISIBLE " + seen, "DONE" };
        for (int i = 0; i < 5; i++) { chipBox(i, tmp); chip(cv, tmp, chips[i], u * 0.4f, i == 4 || i == 1); }
    }
    private void editTouch(MotionEvent e) {
        int a = e.getActionMasked();
        float x = e.getX(0), y = e.getY(0);
        if (a == MotionEvent.ACTION_DOWN) {
            drag = null; dragged = false;
            if (pick != null) {
                for (int i = 0; i < BINDS.length; i++) {
                    cellBox(i, tmp);
                    if (tmp.contains(x, y)) { pick.bind = BINDS[i]; dress(pick); prefs.edit().putInt("pad_bind_" + pick.icon, pick.bind).apply(); }
                }
                pick = null;
            } else if (styles) {
                for (int i = 0; i < PadLook.ALL.length; i++) {
                    styleBox(i, tmp);
                    if (tmp.contains(x, y)) { look = PadLook.ALL[i]; prefs.edit().putString("pad_look", look.name).apply(); again(); }
                }
                chipBox(4, tmp);
                if (tmp.contains(x, y)) styles = false;
            } else {
                int c = -1;
                for (int i = 0; i < 5; i++) { chipBox(i, tmp); if (tmp.contains(x, y)) c = i; }
                Btn h = c < 0 ? hitRound(x, y) : null;
                if (c == 4 || (h != null && h.icon == STAR)) { edit = false; setAlpha(seen / 100f); }
                else if (c == 1) styles = true;
                else if (c == 2) { size = next(SIZES, size); prefs.edit().putInt("pad_size", size).apply(); again(); }
                else if (c == 3) { seen = next(SEEN, seen); prefs.edit().putInt("pad_seen", seen).apply(); }
                else if (c == 0) {
                    SharedPreferences.Editor ed = prefs.edit();
                    for (Btn b : round) { ed.remove("pad_bind_" + b.icon); ed.remove("pad_x_" + b.icon); ed.remove("pad_y_" + b.icon); }
                    ed.remove("pad_size"); ed.remove("pad_seen"); ed.remove("pad_look");
                    ed.commit();
                    size = seen = 100; look = PadLook.ALL[0];
                    for (Btn b : round) b.bind = b.bind0;
                    again();
                } else if (h != null) { drag = h; dragX = x; dragY = y; }
            }
        } else if (a == MotionEvent.ACTION_MOVE && drag != null) {
            if (!dragged && Math.hypot(x - dragX, y - dragY) < u * 0.25f) return;
            dragged = true;
            drag.cx = Math.max(drag.r, Math.min(getWidth() - drag.r, drag.cx + x - dragX));
            drag.cy = Math.max(drag.r, Math.min(getHeight() - drag.r, drag.cy + y - dragY));
            dragX = x; dragY = y;
            dress(drag);
        } else if ((a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) && drag != null) {
            if (dragged) prefs.edit().putFloat("pad_x_" + drag.icon, drag.cx / getWidth()).putFloat("pad_y_" + drag.icon, drag.cy / getHeight()).apply();
            else if (a == MotionEvent.ACTION_UP && drag.icon == EDIT) { edit = false; setAlpha(seen / 100f); }
            else if (a == MotionEvent.ACTION_UP && drag.icon != KEYS) pick = drag;
            drag = null;
        }
        invalidate();
    }

    /* ---- playing ---- */
    private Btn hitRound(float x, float y) {
        Btn best = null;
        float d = 1.12f;                                         // (a little outside counts too; of two, the nearer one)
        for (Btn b : round) {
            if (full && !edit && !b.label.isEmpty()) continue;
            float q = (float) Math.hypot(x - b.cx, y - b.cy) / Math.max(b.r, u * 0.55f);
            if (q < d) { d = q; best = b; }
        }
        return best;
    }
    private Btn hit(float x, float y) {
        if (!shown) return toggle.contains(x, y) ? TOGGLE : NOTHING;
        Btn b = hitRound(x, y);
        if (b != null) return b;
        if (toggle.contains(x, y)) return TOGGLE;
        if (full) for (Btn p : pad) {
            tmp.set(p.box.left, p.box.top, p.box.right, p.box.bottom);
            tmp.inset(-tmp.width() * 0.14f, -tmp.height() * 0.14f);
            if (tmp.contains(x, y)) return p;
        }
        if (x < getWidth() / 2f) return left.id < 0 ? MOVE : NOTHING;
        return right.id < 0 ? LOOK : NOTHING;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (edit) { editTouch(e); return true; }
        int a = e.getActionMasked(), idx = e.getActionIndex(), id = e.getPointerId(idx);
        switch (a) {
        case MotionEvent.ACTION_DOWN: case MotionEvent.ACTION_POINTER_DOWN: {
            float x = e.getX(idx), y = e.getY(idx);
            Btn h = hit(x, y);
            if (h == TOGGLE) { release(); shown = !shown; invalidate(); return true; }
            owner.put(id, h);
            if (h == MOVE) left.down(id, x, y, e.getEventTime());
            else if (h == LOOK || (h == NOTHING && !shown)) right.down(id, x, y, e.getEventTime());
            else if (h.icon == STAR) postDelayed(holdStar, 600);
            else if (h != NOTHING) {
                if ((h.bind & KEY) != 0) WdActivity.nativeKey(h.bind & 0xFF, true);
                if (x > getWidth() / 2f && right.id < 0 && !h.label.isEmpty()) { right.down(id, x, y, e.getEventTime()); right.onBtn = true; }
                send();
            }
            move(e);
            invalidate();
            return true;
        }
        case MotionEvent.ACTION_MOVE:
            move(e);
            return true;
        case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: case MotionEvent.ACTION_CANCEL: {
            if (a == MotionEvent.ACTION_CANCEL) { release(); return true; }
            Btn h = owner.get(id);
            owner.remove(id);
            if (h != null) {
                if (h.icon == STAR) { removeCallbacks(holdStar); full = !full; }
                if (h.icon == EDIT) { holdStar.run(); return true; }
                if (h.icon == KEYS && getContext() instanceof WdActivity) ((WdActivity) getContext()).typing();
                if ((h.bind & KEY) != 0 && !isDown(h)) WdActivity.nativeKey(h.bind & 0xFF, false);
            }
            Stick s = id == left.id ? left : id == right.id ? right : null;
            if (s != null) {
                if (!s.onBtn && !s.moved && e.getEventTime() - s.t0 < 300)
                    WdActivity.nativeTap(e.getX(idx) / getWidth(), e.getY(idx) / getHeight());
                s.up();
            }
            if (a == MotionEvent.ACTION_UP) { release(); return true; }
            send(); invalidate();
            return true;
        }
        }
        return true;
    }

    private void move(MotionEvent e) {
        boolean changed = false;
        for (int i = 0; i < e.getPointerCount(); i++) {
            int id = e.getPointerId(i);
            if (id == left.id) changed |= left.move(e.getX(i), e.getY(i), reach);
            else if (id == right.id) changed |= right.move(e.getX(i), e.getY(i), reach);
        }
        if (hint && shown && (left.moved || right.moved)) {
            hint = false; invalidate();
            prefs.edit().putBoolean("pad_known", true).apply();
        }
        if (changed && shown) send();                             // (the sticks are not drawn: nothing to draw again)
    }

    /** every finger is gone */
    private void release() {
        removeCallbacks(holdStar);
        for (int i = 0; i < owner.size(); i++) if ((owner.valueAt(i).bind & KEY) != 0) WdActivity.nativeKey(owner.valueAt(i).bind & 0xFF, false);
        owner.clear(); left.up(); right.up();
        send(); invalidate();
    }

    private void send() {
        int held = 0;
        for (int i = 0; i < owner.size(); i++) if ((owner.valueAt(i).bind & KEY) == 0) held |= owner.valueAt(i).bind;
        boolean on = shown;                                 // (hidden for a real gamepad: a drag moves nothing)
        WdActivity.nativeSetPad(held & 0xFFFF, (held & LT) != 0 ? 255 : 0, (held & RT) != 0 ? 255 : 0,
                on ? (int) (left.x * 32767) : 0, on ? (int) (left.y * 32767) : 0,
                on ? (int) (right.x * 32767) : 0, on ? (int) (right.y * 32767) : 0);
    }
}
