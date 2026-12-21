package cn.m8.wsscan;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import static cn.m8.wsscan.Duel.*;
import static cn.m8.wsscan.QuickStrategy.Role.*;
import static cn.m8.wsscan.QuickStrategy.Param.*;

/**
 * WSQS v1. The file supplies data only, never actions or executable effects.
 * Bind with validate() against the actual effect-checked deck before use.
 * Decisions read public state, own hand and previously revealed stock only.
 */
final class QuickStrategy {
    enum Role {
        SCOUT("LONE;MEM4"),
        RESCUE("GROW2;RESCUE"),
        GUARD("SAVE;REST15"),
        ALARM("CLOCKFIND;ALARM2"),
        AURA("GLOBAL5;BOOKLOOT"),
        SEARCH("SPIRIT4;GIVE10"),
        BOMB("CLOCKBOMB"),
        BACKUP("BACKPLUS;B1000"),
        DOUBLE("PAIR40;ATK_DOUBLE"),
        RETURN("GROW1;SELFLOW"),
        COMBO("CX4"),
        ASSIST("SUP3;LOOT;FREEZE"),
        COUNTER("ANTIHIGH;B2500"),
        HEAL("EARLY_CX2;SCALE5;PLAY_DROP_HEAL_STOCK"),
        CALL("EXILE3;CALL"),
        SHIELD("EARLY_CLOCK;LOOK3;SHIELD"),
        BOOK("CX:book");
        final String program;
        Role(String program) { this.program = program; }
    }

    enum Param {
        CLOCK_HAND(7),
        CLOCK_LATE(6),
        CLOCK_HEAL_STOCK(10),
        HEAL_DECK(50),
        HEAL_CLOCK(6),
        RESERVE(10),
        SEARCH_HAND(7),
        SEARCH_LIMIT(8),
        SEARCH_DECK(50),
        SEARCH_URGENT(7),
        FREEZE_STOCK(10),
        CALL_STOCK(10),
        CX_DECK_MIN(50),
        CX_DECK_MAX(50),
        CALL_DECK_MIN(50),
        CALL_DECK_MAX(50),
        CALL_ATTACKERS(3),
        RANK_CX_STAGE,
        RANK_CX_HAND,
        RANK_CX,
        RANK_URGENT,
        RANK_HEAL_LATE,
        RANK_SHIELD_READY,
        RANK_SEARCH,
        RANK_COMBO,
        RANK_SHIELD,
        RANK_ALARM,
        RANK_CALL,
        RANK_HEAL,
        RANK_DOUBLE,
        RANK_AURA,
        RANK_READY,
        RANK_OTHER,
        RANK_POWER_UNIT(10000),
        RANK_ZERO,
        CLOCK_ALARM,
        LEVEL_PRIMARY,
        LEVEL_OTHER,
        LEVEL_KEY,
        LEVEL_CX,
        DISCARD_RETURN,
        SAVE_SUPPORT,
        BOOST_FRONT,
        BOOST_WIN,
        BOOST_GAP(10000),
        CX_SHIELD,
        CX_COMBO,
        BACK_SEARCH,
        BACK_DUPLICATE,
        BACK_AURA,
        BACK_ASSIST,
        BACK_EARLY,
        BACK_GUARD,
        BACK_COVER,
        BACK_SHORT,
        FRONT_BASE,
        FRONT_POWER_UNIT(10000),
        FRONT_SOUL,
        FRONT_COST,
        FRONT_SEARCH,
        FRONT_SUPPORT,
        FRONT_COUNTER,
        FRONT_LONE,
        FRONT_RESCUE,
        FRONT_SHIELD,
        FRONT_COMBO,
        FRONT_URGENT,
        FRONT_HEAL,
        FRONT_BOMB,
        FRONT_CALL,
        REPLACE_UNIT(10000),
        FRONT_HEAL_LATE,
        FRONT_SHORT,
        FRONT_SHIELD_FULL,
        LANE_DIRECT,
        LANE_WIN,
        LANE_EQUAL,
        LANE_LOSE,
        FRONT_LOOK,
        FRONT_FIND,
        FRONT_SCOUT,
        FRONT_RESERVE,
        ACT_URGENT,
        ACT_SEARCH,
        ACT_FREEZE,
        ACT_GUARD,
        ACT_SCOUT,
        ORDER_DEFAULT,
        ORDER_DOUBLE,
        ORDER_RESCUE_WAIT,
        ORDER_COMBO,
        ORDER_CALL_FIRST,
        ORDER_CALL_WAIT,
        ORDER_CALL_LAST,
        ORDER_BASE,
        ORDER_SOUL,
        ORDER_EXACT,
        ORDER_OVER,
        ORDER_ZERO,
        ORDER_RESCUE_LAST,
        ORDER_WIN,
        ORDER_EQUAL,
        ORDER_LOSE,
        ORDER_BOMB,
        ORDER_SIDE_CALL;
        final int limit;
        Param() { this(500); }
        Param(int limit) { this.limit = limit; }
    }

    private final Map<String, Role> roles = new HashMap<>();
    private final Map<String, Integer> copies = new HashMap<>();
    private final int[] values = new int[Param.values().length];
    private final String primary;

    private QuickStrategy(String primary) { this.primary = primary; }

    private int w(Param key) { return values[key.ordinal()]; }

    private static void require(boolean ok) throws IOException {
        if (!ok) throw new IOException("专属策略数据无效或卡组与效果不匹配");
    }

    private static int positive(String text, int limit) throws IOException {
        require(text.matches("[1-9][0-9]{0,4}"));
        int n = Integer.parseInt(text);
        require(n <= limit);
        return n;
    }

    static QuickStrategy parse(String text) throws IOException {
        require(text != null && text.length() <= 32768);
        text = text.replace("\r\n", "\n");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            require(c == '\t' || c == '\n' || (c >= 32 && c < 127));
        }
        if (text.endsWith("\n")) text = text.substring(0, text.length() - 1);
        int split = text.lastIndexOf('\n') + 1;
        String body = text.substring(0, split);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(body.getBytes(StandardCharsets.US_ASCII));
            StringBuilder footer = new StringBuilder("SHA256\t");
            for (byte b : digest) footer.append(Integer.toHexString(256 + (b & 255)).substring(1));
            require(text.substring(split).equals(footer.toString()));
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        String[] rows = body.split("\n", -1);
        require(rows[0].equals("WSQS\t1\tBLUE_BOOK\tblue"));
        QuickStrategy q = new QuickStrategy(rows[0].split("\t")[3]);
        int total = 0, books = 0;
        Set<Role> seen = EnumSet.noneOf(Role.class);
        try {
            for (int i = 1; i < rows.length - 1; i++) {
                String[] f = rows[i].split("\t", -1);
                if (f.length == 3 && f[0].equals("PARAM")) {
                    Param k = Param.valueOf(f[1]);
                    require(q.w(k) == 0);
                    q.values[k.ordinal()] = positive(f[2], k.limit);
                } else {
                    require(f.length == 5 && f[0].equals("CARD")
                            && f[1].matches("RZ/[A-Za-z0-9.-]{1,117}"));
                    int n = positive(f[2], 4);
                    Role role = Role.valueOf(f[3]);
                    require(role.program.equals(f[4]) && q.roles.put(f[1], role) == null);
                    q.copies.put(f[1], n);
                    seen.add(role);
                    total += n;
                    if (role == BOOK) books += n;
                }
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("未知策略参数或角色", e);
        }
        for (int n : q.values) require(n > 0);
        require(total == 50 && books == 8 && seen.size() == Role.values().length
                && q.w(CX_DECK_MIN) <= q.w(CX_DECK_MAX)
                && q.w(CALL_DECK_MIN) <= q.w(CALL_DECK_MAX)
                && q.w(SEARCH_URGENT) <= q.w(SEARCH_HAND)
                && q.w(SEARCH_HAND) <= q.w(SEARCH_LIMIT));
        return q;
    }

    void validate(List<Card> deck) throws IOException {
        require(deck != null && deck.size() == 50);
        Map<String, Integer> counts = new HashMap<>();
        for (Card c : deck) {
            require(c != null);
            Role role = roles.get(c.id);
            require(role != null && role.program.equals(c.rule)
                    && Arrays.equals(c.ops, role.program.split(";"))
                    && (role == BOOK ? "cx".equals(c.kind) && "book".equals(c.trigger)
                                     : "char".equals(c.kind)));
            counts.put(c.id, counts.getOrDefault(c.id, 0) + 1);
        }
        require(copies.equals(counts));
    }

    private Role role(Card c) { return roles.get(c.id); }

    private static boolean support(Role r) {
        return r == SEARCH || r == AURA || r == GUARD || r == ASSIST;
    }

    private static boolean in(Side p, String op) {
        return any(p.on(), op) || any(p.hand, op);
    }

    private static boolean paired(Side p, Card c) {
        return count(p.hand, x -> x.cx() && named(c, x)) > 0;
    }

    private static int ready(Side p) {
        return count(p.front(), x -> x.state == 0);
    }

    boolean topBook(Side p) {
        if (p.stock.isEmpty()) return false;
        Card c = top(p.stock);
        return p.known.contains(c) && c.cx() && "book".equals(c.trigger);
    }

    boolean needHeal(Side p) {
        return p.level.size() == 3 && p.clock.size() == 6
                && p.stock.size() >= 2 && p.deck.size() <= w(HEAL_DECK);
    }

    boolean wantClock(Side p) {
        int lv = p.level.size(), t = p.clock.size(), s = p.stock.size();
        boolean shortLane = count(p.hand, x -> x.ch() && p.can(x)) < 3 - p.front().size();
        if (lv == 0) return true;
        if (lv == 1) return p.hand.size() < w(CLOCK_HAND) || shortLane;
        if (lv == 2) return shortLane
                || t < 6 && !any(p.clock, "ALARM2") && any(p.hand, "ALARM2")
                || t == 0 && s >= 2 && any(p.hand, "SCALE5") && count(p.waiting, Card::cx) < 2;
        return t == 0 && s >= w(CLOCK_HEAL_STOCK) && any(p.hand, "SCALE5")
                || t < w(CLOCK_LATE) && shortLane;
    }

    private int rank(Side p, Card c) {
        int l = p.level.size(), s = p.stock.size();
        Role r = role(c);
        if (c.cx()) return count(p.on(), x -> named(x, c)) > 0 ? w(RANK_CX_STAGE)
                : count(p.hand, x -> named(x, c)) > 0 ? w(RANK_CX_HAND) : w(RANK_CX);
        if (r == HEAL && needHeal(p)) return w(RANK_URGENT);
        if (r == HEAL && l == 3 && p.clock.size() >= w(HEAL_CLOCK) && s >= 2) return w(RANK_HEAL_LATE);
        if (r == SHIELD && l >= 2 && s >= 2 && p.can(c)) return w(RANK_SHIELD_READY);
        if (r == SEARCH && !in(p, "SPIRIT4") && l <= 2) return w(RANK_SEARCH);
        if (r == COMBO && paired(p, c) && l <= 2) return w(RANK_COMBO);
        if (r == SHIELD && s >= 2 && (l == 3 || l == 2 && earlyClock(p, c))) return w(RANK_SHIELD);
        if (r == ALARM && l == 2 && !any(p.clock, "ALARM2") && !any(p.hand, "ALARM2")) return w(RANK_ALARM);
        if (r == CALL && l == 3 && s >= 2 && in(p, "SELFLOW")) return w(RANK_CALL);
        if (r == HEAL && p.can(c) && !p.clock.isEmpty()) return w(RANK_HEAL);
        if (r == DOUBLE && in(p, "SPIRIT4")) return w(RANK_DOUBLE);
        if (r == AURA && !in(p, "GLOBAL5")) return w(RANK_AURA);
        return (p.can(c) ? w(RANK_READY) : w(RANK_OTHER)) + c.power / w(RANK_POWER_UNIT)
                + (l == 0 && c.level == 0 ? w(RANK_ZERO) : 0);
    }

    int choose(Duel g, Side p, String q, List<Card> pool, boolean low, int best) {
        // The duel has already ordered these targets by state or lane. Generic
        // hand value must not overrule a spent attacker or pick a rear for -soul.
        if (q.startsWith("减魂 · ") || q.startsWith("冻结 · ") || q.startsWith("横置另一名")) return 0;
        if (q.equals("牺牲其他己方角色") && p.pos(pool.get(0)) < 3 && pool.get(0).state != 0) return 0;
        if (q.startsWith("支付手牌 · 可弃") && !any(p.waiting, "SELFLOW")
                && pool.get(0).hasOp("SELFLOW")) return 0;
        boolean clock = pool == p.hand && low && q.startsWith("可将");
        if (clock && !wantClock(p)) return pool.size();
        int max = Integer.MIN_VALUE;
        for (int i = 0; i < pool.size(); i++) {
            Card c = pool.get(i);
            Role r = role(c);
            int v = (low ? -1 : 1) * rank(p, c);
            if (clock && p.level.size() == 2 && p.clock.size() < 6 && r == ALARM
                    && !any(p.clock, "ALARM2")) v += w(CLOCK_ALARM);
            if (q.startsWith("升级")) {
                v = count(p.level, x -> x.color.equals(c.color)) == 0
                        ? (primary.equals(c.color) ? w(LEVEL_PRIMARY) : w(LEVEL_OTHER)) : 0;
                if (r == ALARM || r == RETURN) v -= w(LEVEL_KEY);
                if (c.cx()) v -= w(LEVEL_CX);
            }
            if (low && r == RETURN && in(p, "CALL")) v += w(DISCARD_RETURN);
            if (low && support(r) && count(p.hand, a -> a.title.equals(c.title))
                    + count(p.on(), a -> a.title.equals(c.title)) == 1) v -= w(SAVE_SUPPORT);
            if (q.contains("力量 +") && p.pos(c) >= 0) {
                int slot = p.pos(c);
                v = slot < 3 ? w(BOOST_FRONT) : 0;
                if (slot < 3 && g.foe(p).stage[slot] != null) {
                    int diff = g.power(1 - p.n, slot) - g.power(p.n, slot);
                    if (diff >= 0 && diff < w(BOOST_GAP)) v += w(BOOST_WIN);
                }
            }
            if (q.startsWith("选择高潮")) {
                v = 0;
                for (Card x : p.front()) if (named(x, c) && x.state == 0) {
                    v = Math.max(v, role(x) == SHIELD && allies(p, x) >= 4 ? w(CX_SHIELD)
                            : role(x) == COMBO && allies(p, x) >= 3 ? w(CX_COMBO) : 1);
                }
                if (g.foe(p).level.size() == 3 && g.foe(p).clock.size() == 6
                        && count(p.front(), a -> a.state == 0 && a.soul + a.extra > 0) > 0) continue;
                if (v < 2 && p.level.size() < 3 && count(p.hand, Card::cx) < 2 && ready(p) < 3) continue;
            }
            if (v > max) { max = v; best = i; }
        }
        return max == Integer.MIN_VALUE ? pool.size() : best;
    }

    private int rearScore(Side p, Role r, int slot) {
        int v;
        if (r == SEARCH) v = any(p.on(), "SPIRIT4") ? w(BACK_DUPLICATE) : w(BACK_SEARCH);
        else if (r == AURA) v = w(BACK_AURA);
        else if (r == ASSIST) {
            v = count(p.front(), x -> x.level() >= 3) > 0 ? w(BACK_ASSIST) : w(BACK_EARLY);
            for (int i = slot - 3; i <= slot - 2; i++) {
                if (p.stage[i] != null && p.stage[i].level() >= 3) v += w(BACK_COVER);
            }
        } else v = w(BACK_GUARD);
        if (p.hand.size() <= 2 && p.front().size() < 2) v -= w(BACK_SHORT);
        return v;
    }

    private int frontScore(Duel g, Side p, Side o, Card c, Role r, int j) {
        int f = p.front().size(), lv = p.level.size(), s = p.stock.size(), h = p.hand.size();
        Card old = p.stage[j], defender = o.stage[j];
        if (g.turn == 1 && f >= 1) return 0;
        if (old != null && !(f == 3 && lv >= 2 && h > 1
                && (r == HEAL && !p.clock.isEmpty() && old.power < c.power
                || r == SHIELD && paired(p, c) && old.level == 0 && p.on().size() == 5))) return 0;
        boolean firstSearch = r == SEARCH && !any(p.on(), "SPIRIT4");
        if (firstSearch && freeBack(p) >= 0) return 0;

        int force = c.power;
        if (r == DOUBLE && any(p.on(), "SPIRIT4")) force += 4000;
        if (r == RETURN && count(p.on(), x -> substring(c, x)) > 0) force += 2500;
        int enemy = g.power(o.n, j);
        int v = w(FRONT_BASE) + force / w(FRONT_POWER_UNIT) + c.soul * w(FRONT_SOUL) - c.cost * w(FRONT_COST);
        if (support(r)) v -= firstSearch ? w(FRONT_SEARCH) : w(FRONT_SUPPORT);
        if (r == COUNTER || r == BACKUP) v -= w(FRONT_COUNTER);
        if (r == SCOUT && p.on().isEmpty()) v -= w(FRONT_LONE);
        if (r == RESCUE && lv == 0) v += w(FRONT_RESCUE);
        if (r == SHIELD && paired(p, c)) v += w(FRONT_SHIELD);
        if (r == COMBO && paired(p, c)) v += w(FRONT_COMBO);
        if (r == HEAL && !p.clock.isEmpty() && h > 1) {
            v += needHeal(p) ? w(FRONT_URGENT) : w(FRONT_HEAL);
            if (lv == 3 && p.clock.size() >= w(HEAL_CLOCK)) v += w(FRONT_HEAL_LATE);
        }
        if (r == BOMB && defender != null && defender.level() > o.level.size()
                && !o.clock.isEmpty()) v += w(FRONT_BOMB);
        if (r == CALL && enemy > 0 && enemy <= force && s >= w(CALL_STOCK)
                && (any(p.waiting, "SELFLOW") || any(p.hand, "SELFLOW"))) v += w(FRONT_CALL);
        if (old != null) v -= old.power / w(REPLACE_UNIT);
        if (f < 3 && g.turn > 1 && h <= 3) v += w(FRONT_SHORT);
        if (r == SHIELD && p.on().size() >= 3) v += w(FRONT_SHIELD_FULL);
        v += enemy == 0 ? w(LANE_DIRECT) : force > enemy ? w(LANE_WIN)
                : force == enemy ? w(LANE_EQUAL) : -w(LANE_LOSE);
        if (r == SHIELD && h <= 4) v += w(FRONT_LOOK);
        if (r == ALARM && s > 0 && !in(p, "SPIRIT4") && lv <= 1) v += w(FRONT_FIND);
        if (r == SCOUT && s > 0 && h > 2) v += w(FRONT_SCOUT);
        if (lv == 2 && s <= w(RESERVE) && in(p, "SHIELD") && c.cost > 0
                && r != SHIELD && any(p.clock, "ALARM2")) v -= w(FRONT_RESERVE);
        return v;
    }

    private int activation(Side p, Side o, Card a) {
        int f = p.front().size(), lv = p.level.size(), s = p.stock.size(), h = p.hand.size();
        Role r = role(a);
        if (r == GUARD && p.pos(a) >= 3 && f > 0) return w(ACT_GUARD);
        if (s <= w(RESERVE) && lv >= 2 && any(p.hand, "SHIELD") && f < 3) return 0;
        if (r == SEARCH && p.pos(a) >= 3 && (h < w(SEARCH_HAND)
                || h < w(SEARCH_LIMIT) && p.deck.size() > w(SEARCH_DECK))) {
            return h < w(SEARCH_URGENT) ? w(ACT_URGENT) : w(ACT_SEARCH);
        }
        if (r == ASSIST && s >= w(FREEZE_STOCK) + (lv >= 3 ? 1 : 0)
                && count(o.on(), x -> x.state == 1) > 0) return w(ACT_FREEZE);
        if (r == SCOUT && (a.state == 1 || f < 3 && h < 3
                || !in(p, "SPIRIT4") && lv <= 1)) return w(ACT_SCOUT);
        return 0;
    }

    DuelTactics.Drop decide(Duel g, Side p, Side o, List<Card> plays, List<Card> acts) {
        DuelTactics.Drop b = new DuelTactics.Drop();
        for (int k = 0; k < plays.size(); k++) {
            Card c = plays.get(k);
            Role r = role(c);
            for (int j = 0; j < (support(r) ? 5 : 3); j++) {
                if (j >= 3 && p.stage[j] != null) continue;
                int v = j >= 3 ? rearScore(p, r, j) : frontScore(g, p, o, c, r, j);
                if (v > b.score) { b.play = k; b.slot = j; b.score = v; }
            }
        }
        for (int k = 0; k < acts.size(); k++) {
            int v = activation(p, o, acts.get(k));
            if (v > b.score) { b.play = plays.size() + k; b.slot = -1; b.score = v; }
        }
        return b;
    }

    // picks[0] is stop; 0..2 are front/direct lanes, 3..5 side attacks.
    int order(Duel g, Side p, Side o, List<Integer> picks, int fallback) {
        int best = fallback, max = 0, left = p.deck.size(), standing = ready(p);
        int need = 28 - o.level.size() * 7 - o.clock.size();
        for (int k = 1; k < picks.size(); k++) {
            int a = picks.get(k), i = a % 3;
            Card c = p.stage[i], e = o.stage[i];
            Role r = role(c);
            int v = k == fallback ? w(ORDER_DEFAULT) : 0;
            if (r == DOUBLE && topBook(p)) v += w(ORDER_DOUBLE);
            if (r == RESCUE) v += standing > 1 ? -w(ORDER_RESCUE_WAIT) : w(ORDER_RESCUE_LAST);
            if (r == COMBO && comboOn(p, c) && left >= w(CX_DECK_MIN)
                    && left <= w(CX_DECK_MAX)) v += w(ORDER_COMBO);
            int n = Math.max(0, g.soul(p.n, i) + (e == null ? 1 : a >= 3 ? -e.level() : 0));
            v += w(ORDER_BASE) + Math.min(n, need) * w(ORDER_SOUL);
            if (n == need) v += w(ORDER_EXACT);
            if (need <= 2 && n > need) v -= (n - need) * w(ORDER_OVER);
            if (e != null && a >= 3) {
                if (n == 0) v -= w(ORDER_ZERO);
                if (hit(p, c)) v -= w(ORDER_SIDE_CALL);
            }
            if (e != null && a < 3) {
                int diff = g.power(p.n, i) - g.power(o.n, i);
                v += diff > 0 ? w(ORDER_WIN) : diff == 0 ? w(ORDER_EQUAL) : -w(ORDER_LOSE);
                if (r == BOMB && e.level() > o.level.size() && !o.clock.isEmpty()) v += w(ORDER_BOMB);
                if (diff >= 0 && hit(p, c)) {
                    v += left <= w(CALL_DECK_MAX) && left >= w(CALL_DECK_MIN)
                            && standing <= w(CALL_ATTACKERS) ? w(ORDER_CALL_FIRST)
                            : standing > 1 ? -w(ORDER_CALL_WAIT) : w(ORDER_CALL_LAST);
                }
            }
            if (v > max) { max = v; best = k; }
        }
        return best;
    }
}
