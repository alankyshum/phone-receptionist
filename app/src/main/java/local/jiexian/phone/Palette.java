package local.jiexian.phone;

/** Every colour the app draws with, in a light and a dark variant. */
final class Palette {
    static final Palette LIGHT=new Palette(false), DARK=new Palette(true);
    final boolean dark;
    final int PAGE,CARD,LINE,FIELD,FIELD_LINE;
    final int INK,BODY,MUTED,HINT;
    final int TEAL,TEAL_DARK,TEAL_SOFT,TEAL_WASH;
    final int GREEN,GREEN_SOFT,AMBER,AMBER_SOFT,RED,RED_SOFT,SLATE,SLATE_SOFT,SKY,SKY_SOFT;
    /** Text on a solid TEAL, GREEN, AMBER, RED or CALLER fill. */
    final int ON;
    final int AMBER_LINE,TEAL_LINE,GREEN_LINE,RED_LINE;
    final int USER_INK,CALLER,TRACK,TRACK_ON,THUMB;

    private Palette(boolean dark){
        this.dark=dark;
        PAGE=dark?0xFF0F141A:0xFFF3F5F7;
        CARD=dark?0xFF1A212B:0xFFFFFFFF;
        LINE=dark?0xFF2C3643:0xFFE5E9EF;
        FIELD=dark?0xFF131A22:0xFFF8FAFC;
        FIELD_LINE=dark?0xFF3A4553:0xFFDCE2EA;
        INK=dark?0xFFF1F5F9:0xFF0F172A;
        BODY=dark?0xFFCBD5E1:0xFF334155;
        MUTED=dark?0xFF9AA8BA:0xFF64748B;
        HINT=dark?0xFF7C8A9D:0xFF94A3B8;
        TEAL=dark?0xFF2DD4BF:0xFF0F766E;
        TEAL_DARK=dark?0xFF99F6E4:0xFF115E59;
        TEAL_SOFT=dark?0xFF134E48:0xFFCCFBF1;
        TEAL_WASH=dark?0xFF10302E:0xFFF0FDFA;
        GREEN=dark?0xFF4ADE80:0xFF15803D;
        GREEN_SOFT=dark?0xFF14371F:0xFFDCFCE7;
        AMBER=dark?0xFFFBBF24:0xFFB45309;
        AMBER_SOFT=dark?0xFF3A2A0B:0xFFFEF3C7;
        RED=dark?0xFFF87171:0xFFB91C1C;
        RED_SOFT=dark?0xFF3F1A1A:0xFFFEE2E2;
        SLATE=dark?0xFFB6C2D2:0xFF475569;
        SLATE_SOFT=dark?0xFF252E3A:0xFFF1F5F9;
        SKY=dark?0xFF38BDF8:0xFF0369A1;
        SKY_SOFT=dark?0xFF0C3247:0xFFE0F2FE;
        ON=dark?0xFF0B1220:0xFFFFFFFF;
        AMBER_LINE=dark?0xFF92711C:0xFFFCD34D;
        TEAL_LINE=dark?0xFF2A8C7E:0xFF5EEAD4;
        GREEN_LINE=dark?0xFF2F8F55:0xFF86EFAC;
        RED_LINE=dark?0xFF7F2D2D:0xFFFECACA;
        USER_INK=dark?0xFFFDE68A:0xFF78350F;
        CALLER=dark?0xFF94A3B8:0xFF334155;
        TRACK=dark?0xFF475569:0xFFCBD5E1;
        TRACK_ON=dark?0xFF0F766E:0xFF5EEAD4;
        THUMB=dark?0xFFCBD5E1:0xFFFFFFFF;
    }
    static Palette of(boolean dark){return dark?DARK:LIGHT;}
    /** A colour at the given opacity, for ripples and selection highlights. */
    static int alpha(int color,int alpha){return (color&0x00FFFFFF)|(alpha<<24);}
}
