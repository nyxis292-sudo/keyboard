package vn.kb;

import android.graphics.*;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import java.util.ArrayList;

public class KeyboardService extends InputMethodService {
    static final String[] LET = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    static final String[] SYM = {"1234567890", "@#$_&-+()/", "*\"':;!?"};
    static final String BASES = "aăâeêioôơuưy";
    static final String MODS = "ăâêôơư";
    static final String[] FORMS = {"aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ", "eéèẻẽẹ", "êếềểễệ", "iíìỉĩị",
            "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ", "uúùủũụ", "ưứừửữự", "yýỳỷỹỵ"};
    static final int CHAR = 0, SHIFT = 1, BACK = 2, SYMS = 3, GLOBE = 4, ENTER = 5, NOP = 6, SPACER = 7, TXT = 8;
    static final int BG = 0xFF26282B, TX = 0xFFE8EAED, HINT = 0xFF9AA0A6, ACC = 0xFF8AB4F8;

    boolean sym, vi;
    int shift = 1;
    long lastShift;
    KbView view;

    /* ---------- Telex ---------- */
    static class C { char b; int t; boolean u; }

    static boolean isV(char b) { return BASES.indexOf(b) >= 0; }

    static ArrayList<C> parse(String w) {
        ArrayList<C> c = new ArrayList<>();
        for (int i = 0; i < w.length(); i++) {
            char ch = w.charAt(i), l = Character.toLowerCase(ch);
            C x = new C();
            x.u = ch != l; x.b = l;
            for (String f : FORMS) {
                int k = f.indexOf(l);
                if (k >= 0) { x.b = f.charAt(0); x.t = k; break; }
            }
            c.add(x);
        }
        return c;
    }

    static int place(ArrayList<C> c) {
        ArrayList<Integer> v = new ArrayList<>();
        for (int i = 0; i < c.size(); i++) if (isV(c.get(i).b)) v.add(i);
        if (v.size() > 1 && c.get(0).b == 'g' && v.get(0) == 1 && c.get(1).b == 'i') v.remove(0);
        for (int k = v.size() - 1; k >= 0; k--) {
            int i = v.get(k);
            if (i > 0 && c.get(i).b == 'u' && c.get(i - 1).b == 'q') v.remove(k);
        }
        if (v.isEmpty()) return -1;
        int m = -1;
        for (int i : v) if (MODS.indexOf(c.get(i).b) >= 0) m = i;
        if (m >= 0) return m;
        if (v.size() == 1) return v.get(0);
        if (v.size() == 2) return v.get(1) < c.size() - 1 ? v.get(1) : v.get(0);
        return v.get(1);
    }

    static String build(ArrayList<C> c, int tone) {
        for (C x : c) x.t = 0;
        int i = place(c);
        if (i >= 0) c.get(i).t = tone;
        StringBuilder s = new StringBuilder();
        for (C x : c) {
            char o = x.t > 0 ? FORMS[BASES.indexOf(x.b)].charAt(x.t) : x.b;
            s.append(x.u ? Character.toUpperCase(o) : o);
        }
        return s.toString();
    }

    static int lastV(ArrayList<C> c, char base) {
        for (int i = c.size() - 1; i >= 0; i--) {
            if (c.get(i).b == base) return i;
            if (isV(c.get(i).b)) return -1;
        }
        return -1;
    }

    static String telex(String word, char ch) {
        ArrayList<C> c = parse(word);
        int tone = 0;
        for (C x : c) if (x.t > 0) tone = x.t;
        char lc = Character.toLowerCase(ch);
        boolean up = ch != lc;
        C last = c.isEmpty() ? null : c.get(c.size() - 1);
        int ti = "zsfrxj".indexOf(lc);
        if (ti >= 0) {
            boolean hasV = false;
            for (C x : c) if (isV(x.b)) hasV = true;
            if (!hasV) return null;
            if (ti == 0 && tone == 0) return null;
            if (ti != 0 && ti == tone) return build(c, 0) + ch;
            return build(c, ti);
        }
        if (lc == 'd') {
            if (last != null && last.b == 'd') { last.b = 'đ'; return build(c, tone); }
            if (last != null && last.b == 'đ') { last.b = 'd'; return build(c, tone) + ch; }
            return null;
        }
        if (lc == 'a' || lc == 'e' || lc == 'o') {
            char hat = lc == 'a' ? 'â' : lc == 'e' ? 'ê' : 'ô';
            int i1 = lastV(c, lc), i2 = lastV(c, hat);
            if (i1 >= 0) { c.get(i1).b = hat; return build(c, tone); }
            if (i2 >= 0) { c.get(i2).b = lc; return build(c, tone) + ch; }
            return null;
        }
        if (lc == 'w') {
            int L = -1;
            for (int k = c.size() - 1; k >= 0; k--) if (isV(c.get(k).b)) { L = k; break; }
            if (L < 0) {
                C x = new C(); x.b = 'ư'; x.u = up; c.add(x);
                return build(c, tone);
            }
            char lb = c.get(L).b;
            C pv = L > 0 ? c.get(L - 1) : null, q = L > 1 ? c.get(L - 2) : null;
            if (lb == 'a' || lb == 'o' || lb == 'u') {
                c.get(L).b = lb == 'a' ? 'ă' : lb == 'o' ? 'ơ' : 'ư';
                if (lb == 'o' && pv != null && pv.b == 'u' && !(q != null && q.b == 'q')) pv.b = 'ư';
                return build(c, tone);
            }
            if (lb == 'ă' || lb == 'ơ' || lb == 'ư') {
                c.get(L).b = lb == 'ă' ? 'a' : lb == 'ơ' ? 'o' : 'u';
                if (lb == 'ơ' && pv != null && pv.b == 'ư') pv.b = 'u';
                return build(c, tone) + ch;
            }
        }
        return null;
    }

    /* ---------- soạn thảo ---------- */
    void ins(String t) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.commitText(t, 1);
        afterEdit();
    }

    void typeChar(char ch) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (vi && Character.isLetter(ch)) {
            CharSequence b = ic.getTextBeforeCursor(30, 0);
            if (b != null) {
                int n = b.length(), s = n;
                while (s > 0 && Character.isLetter(b.charAt(s - 1))) s--;
                String w = b.subSequence(s, n).toString();
                String r = telex(w, ch);
                if (r != null) {
                    ic.beginBatchEdit();
                    ic.deleteSurroundingText(w.length(), 0);
                    ic.commitText(r, 1);
                    ic.endBatchEdit();
                    afterEdit();
                    return;
                }
            }
        }
        ins(String.valueOf(ch));
    }

    void back() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) ic.commitText("", 1);
        else {
            CharSequence b = ic.getTextBeforeCursor(2, 0);
            boolean sur = b != null && b.length() == 2 && Character.isLowSurrogate(b.charAt(1))
                    && Character.isHighSurrogate(b.charAt(0));
            ic.deleteSurroundingText(sur ? 2 : 1, 0);
        }
        afterEdit();
    }

    void enter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        EditorInfo ei = getCurrentInputEditorInfo();
        int a = ei == null ? 0 : ei.imeOptions & EditorInfo.IME_MASK_ACTION;
        if (ei != null && (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0
                && a != EditorInfo.IME_ACTION_NONE && a != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(a);
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
            if (shift != 2) { shift = 1; refresh(); }
        }
    }

    void afterEdit() {
        if (shift == 2) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence b = ic.getTextBeforeCursor(2, 0);
        int n = b == null ? 0 : b.length();
        boolean want = n == 0 || b.charAt(n - 1) == '\n'
                || (n == 2 && ".!?".indexOf(b.charAt(0)) >= 0 && Character.isWhitespace(b.charAt(1)));
        int w = want ? 1 : 0;
        if (w != shift) { shift = w; refresh(); }
    }

    void refresh() { if (view != null) view.rebuild(); }

    @Override public View onCreateInputView() { view = new KbView(); return view; }

    @Override public void onStartInputView(EditorInfo ei, boolean restarting) {
        sym = false;
        if (shift != 2) shift = 0;
        afterEdit();
        refresh();
    }

    @Override public boolean onEvaluateFullscreenMode() { return false; }

    /* ---------- giao diện (vẽ bằng Canvas) ---------- */
    class Key {
        String label = "", out = "";
        int act, icon, style;
        float w = 1;
        boolean down, accent, lock;
        RectF r = new RectF();
    }

    class KbView extends View {
        final float d = getResources().getDisplayMetrics().density;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Typeface med = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        final ArrayList<ArrayList<Key>> rows = new ArrayList<>();
        final SparseArray<Key> pressed = new SparseArray<>();
        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable rep = new Runnable() {
            public void run() { back(); h.postDelayed(this, 55); }
        };
        final Path SH = new Path(), BK = new Path(), EN = new Path();

        KbView() {
            super(KeyboardService.this);
            SH.moveTo(12, 4); SH.lineTo(20, 13); SH.lineTo(15, 13); SH.lineTo(15, 20);
            SH.lineTo(9, 20); SH.lineTo(9, 13); SH.lineTo(4, 13); SH.close();
            BK.moveTo(22, 3); BK.lineTo(7, 3); BK.lineTo(1, 12); BK.lineTo(7, 21); BK.lineTo(22, 21); BK.close();
            EN.moveTo(19, 7); EN.lineTo(19, 11); EN.lineTo(5.8f, 11); EN.lineTo(9.4f, 7.4f); EN.lineTo(8, 6);
            EN.lineTo(2, 12); EN.lineTo(8, 18); EN.lineTo(9.4f, 16.6f); EN.lineTo(5.8f, 13);
            EN.lineTo(21, 13); EN.lineTo(21, 7); EN.close();
            rebuild();
        }

        float rowH() { return getResources().getConfiguration().screenHeightDp <= 560 ? 42 : 50; }

        Key mk(ArrayList<Key> r, int act, String label, int icon, int style, float w) {
            Key k = new Key();
            k.act = act; k.label = label; k.icon = icon; k.style = style; k.w = w;
            r.add(k);
            return k;
        }

        void letter(ArrayList<Key> r, char c) {
            String o = (!sym && shift > 0) ? String.valueOf(Character.toUpperCase(c)) : String.valueOf(c);
            mk(r, CHAR, o, 0, 0, 1).out = o;
        }

        ArrayList<Key> row() { ArrayList<Key> r = new ArrayList<>(); rows.add(r); return r; }

        void rebuild() {
            rows.clear();
            String[] L = sym ? SYM : LET;
            ArrayList<Key> r = row();
            for (char c : L[0].toCharArray()) letter(r, c);
            r = row();
            if (!sym) mk(r, SPACER, "", 0, 0, .5f);
            for (char c : L[1].toCharArray()) letter(r, c);
            if (!sym) mk(r, SPACER, "", 0, 0, .5f);
            r = row();
            if (!sym) {
                Key k = mk(r, SHIFT, "", 1, 1, 1.5f);
                k.accent = shift > 0; k.lock = shift == 2;
            } else mk(r, NOP, "=\\<", 0, 1, 1.5f);
            for (char c : L[2].toCharArray()) letter(r, c);
            mk(r, BACK, "", 2, 1, 1.5f);
            r = row();
            mk(r, SYMS, sym ? "ABC" : "?123", 0, 1, 1.5f);
            mk(r, GLOBE, "", 3, 1, 1).accent = vi;
            mk(r, TXT, ",", 0, 1, 1).out = ",";
            mk(r, TXT, vi ? "Tiếng Việt" : "English", 0, 2, 4).out = " ";
            mk(r, TXT, ".", 0, 1, 1).out = ".";
            mk(r, ENTER, "", 4, 3, 1.5f);
            arrange();
            invalidate();
        }

        void arrange() {
            int W = getWidth();
            if (W == 0) return;
            float wrap = Math.min(W, 640 * d), left = (W - wrap) / 2 + 3 * d, avail = wrap - 6 * d;
            float rh = rowH() * d, y = 8 * d;
            for (ArrayList<Key> r : rows) {
                float tw = 0;
                for (Key k : r) tw += k.w;
                float u = (avail - 5 * d * (r.size() - 1)) / tw, x = left;
                for (Key k : r) {
                    k.r.set(x, y, x + u * k.w, y + rh);
                    x += u * k.w + 5 * d;
                }
                y += rh + 8 * d;
            }
        }

        @Override protected void onMeasure(int wm, int hm) {
            setMeasuredDimension(MeasureSpec.getSize(wm), (int) ((40 + 4 * rowH()) * d));
        }

        @Override protected void onSizeChanged(int w, int h2, int ow, int oh) { arrange(); }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            h.removeCallbacks(rep);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(BG);
            for (ArrayList<Key> r : rows) for (Key k : r) {
                if (k.act == SPACER) continue;
                if (k.down) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor((HINT & 0xFFFFFF) | 0x47000000);
                    c.drawRoundRect(k.r, 8 * d, 8 * d, p);
                }
                int col = (k.accent || k.act == ENTER) ? ACC : (k.style == 2 ? HINT : TX);
                p.setColor(col);
                if (k.icon > 0) icon(c, k);
                else {
                    p.setStyle(Paint.Style.FILL);
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTypeface(k.style == 1 ? med : Typeface.DEFAULT);
                    p.setTextSize((k.style == 0 ? 22 : k.style == 1 ? 16 : 14) * d);
                    c.drawText(k.label, k.r.centerX(), k.r.centerY() - (p.descent() + p.ascent()) / 2, p);
                }
            }
        }

        void icon(Canvas c, Key k) {
            c.save();
            c.translate(k.r.centerX() - 12 * d, k.r.centerY() - 12 * d);
            c.scale(d, d);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeCap(Paint.Cap.ROUND);
            switch (k.icon) {
                case 1:
                    p.setStyle(k.lock ? Paint.Style.FILL_AND_STROKE : Paint.Style.FILL);
                    p.setStrokeWidth(2.5f);
                    c.drawPath(SH, p);
                    break;
                case 2:
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2);
                    c.drawPath(BK, p);
                    c.drawLine(11, 9, 17, 15, p);
                    c.drawLine(17, 9, 11, 15, p);
                    break;
                case 3:
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f);
                    c.drawCircle(12, 12, 9, p);
                    c.drawOval(8, 3, 16, 21, p);
                    c.drawLine(3, 12, 21, 12, p);
                    break;
                default:
                    p.setStyle(Paint.Style.FILL);
                    c.drawPath(EN, p);
            }
            c.restore();
        }

        Key hit(float x, float y) {
            for (ArrayList<Key> r : rows) for (Key k : r) {
                if (k.act == SPACER) continue;
                RectF q = k.r;
                if (x >= q.left - 2.5f * d && x <= q.right + 2.5f * d
                        && y >= q.top - 4 * d && y <= q.bottom + 4 * d) return k;
            }
            return null;
        }

        void fire(Key k) {
            switch (k.act) {
                case CHAR:
                    typeChar(k.out.charAt(0));
                    if (shift == 1) { shift = 0; rebuild(); }
                    break;
                case SHIFT: {
                    long now = SystemClock.uptimeMillis();
                    if (shift == 2) shift = 0;
                    else if (now - lastShift < 350) shift = 2;
                    else shift = shift > 0 ? 0 : 1;
                    lastShift = now;
                    rebuild();
                    break;
                }
                case BACK: back(); break;
                case SYMS: sym = !sym; rebuild(); break;
                case GLOBE: vi = !vi; rebuild(); break;
                case ENTER: enter(); break;
                case TXT: ins(k.out); break;
            }
        }

        void release(int id) {
            Key k = pressed.get(id);
            if (k == null) return;
            k.down = false;
            if (k.act == BACK) h.removeCallbacks(rep);
            pressed.remove(id);
            invalidate();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked(), i = e.getActionIndex();
            switch (a) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: {
                    Key k = hit(e.getX(i), e.getY(i));
                    if (k != null) {
                        pressed.put(e.getPointerId(i), k);
                        k.down = true;
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        invalidate();
                        fire(k);
                        if (k.act == BACK) h.postDelayed(rep, 380);
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                    release(e.getPointerId(i));
                    break;
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(rep);
                    for (int j = 0; j < pressed.size(); j++) pressed.valueAt(j).down = false;
                    pressed.clear();
                    invalidate();
                    break;
            }
            return true;
        }
    }
}
