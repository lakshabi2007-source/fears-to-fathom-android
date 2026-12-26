package com.galvan.volvisionmods;

/**
 * How the touch buttons look: only colours and a kind of drawing, no picture files. The console ones show the button that is
 * pressed (the letter or the shape) in place of the action's picture.
 */
final class PadLook {
    static final int GLASS = 0, GLOW = 1, FLAT = 2, METAL = 3, FIRE = 4, CUT = 5, GEAR = 6, DARK = 7, COMIC = 8, CLEAR = 9, DOME = 10, DISC = 11, SOLID = 12, RAINBOW = 13, FACET = 14, PLASMA = 15;
    /** which letters and shapes: none (the action's picture), Xbox, PlayStation, Switch */
    static final int PICTURES = 0, XBOX = 1, SHAPES = 2, NINTENDO = 3;

    final String name; final int kind, signs;
    final int top, mid, low;             // the face, from above to below
    final int rim, shine, press, icon;   // the edge, its thin light line, the face while it is held, the picture
    PadLook(String name, int kind, int signs, int top, int mid, int low, int rim, int shine, int press, int icon) {
        this.name = name; this.kind = kind; this.signs = signs; this.top = top; this.mid = mid; this.low = low;
        this.rim = rim; this.shine = shine; this.press = press; this.icon = icon;
    }
    static final PadLook[] ALL = {
        new PadLook("GALVAN", PLASMA, PICTURES, 0x78141A16, 0x780D1410, 0x78070B08, 0xFF62D61E, 0xFFB9C2C4, 0xFF8CFF2E, 0xFFF4FFEA),
        new PadLook("GLASS", GLASS, PICTURES, 0x96C8C8D2, 0x6E5A5A64, 0x6E323238, 0xFF41C41F, 0xFFB6F59A, 0xFF7DFF3A, 0xFFE4E4E6),
        new PadLook("XBOX 360", DOME, XBOX, 0xE66A6E74, 0xE63A3D42, 0xE61C1E21, 0xFF15171A, 0xFFB9BEC6, 0xFFFFFFFF, 0xFFF4F4F6),
        new PadLook("PS4", DISC, SHAPES, 0xE63C3F47, 0xE61D1F25, 0xE60C0D11, 0xFF4A4E58, 0xFF9AA0AC, 0xFF6F7684, 0xFFE8EAF0),
        new PadLook("SWITCH", SOLID, NINTENDO, 0xF0383A3E, 0xF02B2D30, 0xF0222427, 0xFF0AB9E6, 0xFFFF4A3D, 0xFF85898F, 0xFFFFFFFF),
        new PadLook("RGB PRO", RAINBOW, SHAPES, 0xEB3A3D46, 0xEB15161B, 0xEB08090C, 0xFFFF3B30, 0xFFFFFFFF, 0xFF7A8090, 0xFFE8EAF0),
        new PadLook("PURPLE PRO", FACET, SHAPES, 0xEB4A4B50, 0xEB1E1F22, 0xEB101113, 0xFF7A2BFF, 0xFFC77DFF, 0xFFB46BFF, 0xFFC9CBD0),
        new PadLook("NEON", GLOW, PICTURES, 0x6E101424, 0x78080A16, 0x82040510, 0, 0xFFFFFFFF, 0, 0xFFFFFFFF),
        new PadLook("FLAT", FLAT, PICTURES, 0x38000000, 0x38000000, 0x38000000, 0xFFFFFFFF, 0, 0xFFFFFFFF, 0xFFFFFFFF),
        new PadLook("GOLD", METAL, PICTURES, 0xE65A4310, 0xE62E210A, 0xE6171004, 0xFFD9A62B, 0xFFFFEDB0, 0xFFFFD769, 0xFFFFE08A),
        new PadLook("FIRE", FIRE, PICTURES, 0xE68A1C05, 0xE6C93A08, 0xE6FF9A1F, 0xFFFF6A13, 0xFFFFE07A, 0xFFFFD24A, 0xFFFFF1D0),
        new PadLook("CRYSTAL", CUT, PICTURES, 0xC8BFF1FF, 0xB44BA8DC, 0xB4164E86, 0xFFE6FBFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF),
        new PadLook("SHADOW", DARK, PICTURES, 0xDC2A2036, 0xDC120D1A, 0xDC060409, 0xFF8E4DFF, 0xFFD9B8FF, 0xFF8E4DFF, 0xFFE9DCFF),
        new PadLook("COMIC", COMIC, PICTURES, 0, 0, 0, 0xFF111111, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF),
        new PadLook("CLEAR", CLEAR, PICTURES, 0, 0, 0, 0, 0, 0xFFFFFFFF, 0xFFFFFFFF),
    };
}
