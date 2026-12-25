package com.palisade.aawidget;

/**
 * 작은 QR 코드 만들기 (라이브러리 없이). 오류 복원 수준 L 고정.
 * 앞부분(주소)은 바이트, 뒷부분(숫자)은 숫자 모드로 담습니다. 숫자 모드는 3자리에 10비트라 base64 보다 약 25% 더 들어갑니다.
 */
public final class QrCode {
    private QrCode() {
    }

    /** 수준 L 의 블록당 복원 바이트, 블록 수 (버전 1~40) */
    private static final int[] ECC = {0, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30,
            26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30};
    private static final int[] BLOCKS = {0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10,
            12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25};

    /** 버전 v 에 들어가는 숫자 개수 (주소 prefixLen 바이트를 뺀 뒤) */
    public static int digitCapacity(int v, int prefixLen) {
        int bits = dataBytes(v) * 8 - 4 - (v < 10 ? 8 : 16) - prefixLen * 8 - 4 - numBits(v);
        if (bits <= 0) return 0;
        int rest = bits % 10;
        int n = bits / 10 * 3 + (rest >= 7 ? 2 : rest >= 4 ? 1 : 0);
        return Math.min(n, (1 << numBits(v)) - 1);
    }

    private static int numBits(int v) {
        return v < 10 ? 10 : v < 27 ? 12 : 14;
    }

    private static int rawBits(int v) {
        int r = (16 * v + 128) * v + 64;
        if (v >= 2) {
            int a = v / 7 + 2;
            r -= (25 * a - 10) * a - 55;
            if (v >= 7) r -= 36;
        }
        return r;
    }

    private static int dataBytes(int v) {
        return rawBits(v) / 8 - ECC[v] * BLOCKS[v];
    }

    /** [행][열] true = 검은 칸. maxVersion 안에 안 들어가면 null. */
    public static boolean[][] make(String prefix, String digits, int maxVersion) {
        byte[] p;
        try {
            p = prefix.getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return null;
        }
        int v = 1;
        while (v <= maxVersion && digitCapacity(v, p.length) < digits.length()) v++;
        if (v > maxVersion) return null;

        Bits b = new Bits(dataBytes(v));
        b.add(4, 4);
        b.add(p.length, v < 10 ? 8 : 16);
        for (byte x : p) b.add(x & 0xFF, 8);
        b.add(1, 4);
        b.add(digits.length(), numBits(v));
        for (int i = 0; i < digits.length(); i += 3) {
            int n = Math.min(3, digits.length() - i);
            b.add(Integer.parseInt(digits.substring(i, i + n)), n * 3 + 1);
        }
        b.finish();
        byte[] all = interleave(b.d, v);

        boolean[][] best = null;
        int bestScore = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] m = draw(all, v, mask);
            int s = penalty(m);
            if (s < bestScore) {
                bestScore = s;
                best = m;
            }
        }
        return best;
    }

    private static final class Bits {
        final byte[] d;
        int n;

        Bits(int bytes) {
            d = new byte[bytes];
        }

        void add(int val, int len) {
            for (int i = len - 1; i >= 0; i--, n++) if ((val >>> i & 1) != 0) d[n >> 3] |= 0x80 >> (n & 7);
        }

        void finish() {
            n = Math.min(d.length * 8, n + 4);
            int at = (n + 7) / 8;
            for (int pad = 0xEC; at < d.length; at++, pad ^= 0xEC ^ 0x11) d[at] = (byte) pad;
        }
    }

    private static byte[] interleave(byte[] data, int v) {
        int nb = BLOCKS[v], ecc = ECC[v], raw = rawBits(v) / 8;
        int shortBlocks = nb - raw % nb, shortLen = raw / nb - ecc;
        byte[] gen = generator(ecc);
        byte[][] ds = new byte[nb][], es = new byte[nb][];
        for (int i = 0, k = 0; i < nb; i++) {
            int len = shortLen + (i < shortBlocks ? 0 : 1);
            ds[i] = new byte[len];
            System.arraycopy(data, k, ds[i], 0, len);
            es[i] = remainder(ds[i], gen);
            k += len;
        }
        byte[] out = new byte[raw];
        int o = 0;
        for (int i = 0; i <= shortLen; i++) for (byte[] x : ds) if (i < x.length) out[o++] = x[i];
        for (int i = 0; i < ecc; i++) for (byte[] x : es) out[o++] = x[i];
        return out;
    }

    private static int mul(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = z << 1 ^ (z >>> 7) * 0x11D;
            z ^= (y >>> i & 1) * x;
        }
        return z;
    }

    private static byte[] generator(int deg) {
        byte[] r = new byte[deg];
        r[deg - 1] = 1;
        int root = 1;
        for (int i = 0; i < deg; i++) {
            for (int j = 0; j < deg; j++) {
                r[j] = (byte) mul(r[j] & 0xFF, root);
                if (j + 1 < deg) r[j] ^= r[j + 1];
            }
            root = mul(root, 2);
        }
        return r;
    }

    private static byte[] remainder(byte[] data, byte[] gen) {
        byte[] r = new byte[gen.length];
        for (byte x : data) {
            int f = (x ^ r[0]) & 0xFF;
            System.arraycopy(r, 1, r, 0, r.length - 1);
            r[r.length - 1] = 0;
            for (int i = 0; i < r.length; i++) r[i] ^= (byte) mul(gen[i] & 0xFF, f);
        }
        return r;
    }

    private static boolean[][] draw(byte[] all, int v, int mask) {
        int size = v * 4 + 17;
        boolean[][] m = new boolean[size][size], fn = new boolean[size][size];
        for (int i = 0; i < size; i++) {
            set(m, fn, 6, i, i % 2 == 0);
            set(m, fn, i, 6, i % 2 == 0);
        }
        finder(m, fn, 3, 3);
        finder(m, fn, size - 4, 3);
        finder(m, fn, 3, size - 4);
        int[] al = align(v);
        for (int i = 0; i < al.length; i++) for (int j = 0; j < al.length; j++) {
            if (i == 0 && j == 0 || i == 0 && j == al.length - 1 || i == al.length - 1 && j == 0) continue;
            for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++)
                set(m, fn, al[i] + y, al[j] + x, Math.max(Math.abs(x), Math.abs(y)) != 1);
        }
        int f = 1 << 3 | mask, rem = f; // 수준 L = 01
        for (int i = 0; i < 10; i++) rem = rem << 1 ^ (rem >>> 9) * 0x537;
        int fb = (f << 10 | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) set(m, fn, i, 8, bit(fb, i));
        set(m, fn, 7, 8, bit(fb, 6));
        set(m, fn, 8, 8, bit(fb, 7));
        set(m, fn, 8, 7, bit(fb, 8));
        for (int i = 9; i < 15; i++) set(m, fn, 8, 14 - i, bit(fb, i));
        for (int i = 0; i < 8; i++) set(m, fn, 8, size - 1 - i, bit(fb, i));
        for (int i = 8; i < 15; i++) set(m, fn, size - 15 + i, 8, bit(fb, i));
        set(m, fn, size - 8, 8, true);
        if (v >= 7) {
            int r = v;
            for (int i = 0; i < 12; i++) r = r << 1 ^ (r >>> 11) * 0x1F25;
            int vb = v << 12 | r;
            for (int i = 0; i < 18; i++) {
                int a = size - 11 + i % 3, c = i / 3;
                set(m, fn, a, c, bit(vb, i));
                set(m, fn, c, a, bit(vb, i));
            }
        }
        int k = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) for (int j = 0; j < 2; j++) {
                int x = right - j;
                int y = (right + 1 & 2) == 0 ? size - 1 - vert : vert;
                if (fn[y][x]) continue;
                boolean on = k < all.length * 8 && (all[k >> 3] >>> 7 - (k & 7) & 1) != 0;
                k++;
                m[y][x] = on ^ masked(mask, y, x);
            }
        }
        return m;
    }

    private static boolean masked(int mask, int y, int x) {
        switch (mask) {
            case 0: return (x + y) % 2 == 0;
            case 1: return y % 2 == 0;
            case 2: return x % 3 == 0;
            case 3: return (x + y) % 3 == 0;
            case 4: return (x / 3 + y / 2) % 2 == 0;
            case 5: return x * y % 2 + x * y % 3 == 0;
            case 6: return (x * y % 2 + x * y % 3) % 2 == 0;
            default: return ((x + y) % 2 + x * y % 3) % 2 == 0;
        }
    }

    private static boolean bit(int v, int i) {
        return (v >>> i & 1) != 0;
    }

    private static void set(boolean[][] m, boolean[][] fn, int y, int x, boolean on) {
        m[y][x] = on;
        fn[y][x] = true;
    }

    private static void finder(boolean[][] m, boolean[][] fn, int cy, int cx) {
        for (int y = -4; y <= 4; y++) for (int x = -4; x <= 4; x++) {
            int yy = cy + y, xx = cx + x, d = Math.max(Math.abs(x), Math.abs(y));
            if (yy >= 0 && yy < m.length && xx >= 0 && xx < m.length) set(m, fn, yy, xx, d != 2 && d != 4);
        }
    }

    private static int[] align(int v) {
        if (v == 1) return new int[0];
        int n = v / 7 + 2, size = v * 4 + 17;
        int step = (v * 8 + n * 3 + 5) / (n * 4 - 4) * 2;
        int[] r = new int[n];
        r[0] = 6;
        for (int i = n - 1, p = size - 7; i >= 1; i--, p -= step) r[i] = p;
        return r;
    }

    private static int penalty(boolean[][] m) {
        int n = m.length, s = 0, dark = 0;
        for (int dir = 0; dir < 2; dir++) for (int a = 0; a < n; a++) {
            int run = 0, hist = 0;
            boolean last = false;
            for (int b = 0; b < n; b++) {
                boolean c = dir == 0 ? m[a][b] : m[b][a];
                if (b > 0 && c == last) run++;
                else run = 1;
                last = c;
                if (run == 5) s += 3;
                else if (run > 5) s++;
                hist = (hist << 1 | (c ? 1 : 0)) & 0x7FF;
                if (b >= 10 && (hist == 0x5D || hist == 0x5D0)) s += 40;
            }
        }
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            if (m[y][x]) dark++;
            if (y + 1 < n && x + 1 < n && m[y][x] == m[y][x + 1] && m[y][x] == m[y + 1][x] && m[y][x] == m[y + 1][x + 1]) s += 3;
        }
        return s + Math.abs(dark * 20 - n * n * 10) / (n * n) * 10;
    }
}
