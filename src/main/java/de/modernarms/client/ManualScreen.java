package de.modernarms.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The field manual: an olive-bound book open at a two-page spread, its chapters as tabs down the left. The text of
 * each chapter comes from the language file (one string, paragraphs split at line breaks, bullets starting with "•"),
 * is wrapped to the page and laid out over as many pages as it needs; every chapter starts on a fresh page.
 */
public class ManualScreen extends Screen {
    private static final String[] CHAPTERS = de.modernarms.item.FieldManualItem.CHAPTERS;
    private static final int BOOK_W = 300, BOOK_H = 190, PAGE_W = 126, LINE = 10, TOP = 14, LINES = 15;
    private static final int TAB_H = 10, TAB_GAP = CHAPTERS.length * (TAB_H + 1) - 1 > BOOK_H ? 0 : 1;
    /** Wide enough for the longest chapter title in the current language. */
    private int TAB_W = 86;
    private static final int PAPER = 0xFFEDE6D0, INK = 0xFF2C2A22, TITLE = 0xFF3E5226, COVER = 0xFF3B4628, COVER_D = 0xFF262E1A;
    /** The spread open when the manual was last closed. */
    private static int lastSpread;

    /** A line of text; or the first line of a picture (which takes {@link #IMG_LINES} lines), or a line it covers. */
    private record Line(FormattedCharSequence text, int indent, @org.jetbrains.annotations.Nullable net.minecraft.resources.ResourceLocation image,
                        boolean covered) {
        Line(FormattedCharSequence text, int indent) {
            this(text, indent, null, false);
        }
    }

    /** Lines a picture takes (16:9 across the page). */
    private static final int IMG_LINES = 7;

    private record Page(int chapter, boolean first, List<Line> lines) {}

    private final List<Page> pages = new ArrayList<>();
    private final int[] chapterPage = new int[CHAPTERS.length];
    private int spread;

    public ManualScreen() {
        super(Component.translatable("screen.modernarms.manual"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new ManualScreen());
    }

    @Override
    protected void init() {
        pages.clear();
        for (int c = 0; c < CHAPTERS.length; c++) {
            chapterPage[c] = pages.size();
            List<Line> all = new ArrayList<>();
            String[] paras = I18n.get("manual.modernarms.ch." + CHAPTERS[c] + ".text").split("\n");
            for (int i = 0; i < paras.length; i++) {
                String p = paras[i];
                if (p.startsWith("[img:") && p.endsWith("]")) {
                    // a picture: a line of air above it, its lines, kept on one page
                    if (i > 0) all.add(new Line(FormattedCharSequence.EMPTY, 0));
                    all.add(new Line(FormattedCharSequence.EMPTY, 0, de.modernarms.ModernArms.id("textures/gui/manual/" + p.substring(5, p.length() - 1) + ".png"), false));
                    for (int k = 1; k < IMG_LINES; k++) all.add(new Line(FormattedCharSequence.EMPTY, 0, null, true));
                    continue;
                }
                boolean bullet = p.startsWith("•");
                // a little air between paragraphs, none between the items of a list
                if (i > 0 && !(bullet && paras[i - 1].startsWith("•"))) all.add(new Line(FormattedCharSequence.EMPTY, 0));
                if (bullet) {
                    List<FormattedCharSequence> w = font.split(Component.literal(p.substring(1).trim()), PAGE_W - 8);
                    for (int k = 0; k < w.size(); k++)
                        all.add(new Line(k == 0 ? FormattedCharSequence.composite(Component.literal("• ").getVisualOrderText(), w.get(k)) : w.get(k),
                                k == 0 ? 0 : 7));
                } else {
                    for (FormattedCharSequence s : font.split(Component.literal(p), PAGE_W)) all.add(new Line(s, 0));
                }
            }
            // the first page of a chapter has its title over the first two lines
            int at = 0;
            boolean first = true;
            do {
                int room = first ? LINES - 2 : LINES;
                int end = Math.min(all.size(), at + room);
                // a picture is not cut in two: it goes over to the next page
                for (int k = at; k < end; k++)
                    if (all.get(k).image() != null && k + IMG_LINES > end && k > at) {
                        end = k;
                        break;
                    }
                pages.add(new Page(c, first, new ArrayList<>(all.subList(at, end))));
                at = end;
                first = false;
            } while (at < all.size());
        }
        spread = Mth.clamp(lastSpread, 0, maxSpread());
        int widest = 0;
        for (String c : CHAPTERS) widest = Math.max(widest, font.width(I18n.get("manual.modernarms.ch." + c)));
        TAB_W = Mth.clamp(widest + 8, 70, Math.max(70, width - BOOK_W - 12));
    }

    private int maxSpread() {
        return (pages.size() - 1) / 2;
    }

    private int bookX() {
        return (width - (TAB_W + 6 + BOOK_W)) / 2 + TAB_W + 6;
    }

    private int bookY() {
        return (height - BOOK_H) / 2;
    }

    private int tabX() {
        return bookX() - TAB_W - 6;
    }

    private int tabY(int i) {
        return bookY() + i * (TAB_H + TAB_GAP);
    }

    private boolean prevHover(double mx, double my) {
        return spread > 0 && mx >= bookX() + 6 && mx < bookX() + 24 && my >= bookY() + BOOK_H - 16 && my < bookY() + BOOK_H - 4;
    }

    private boolean nextHover(double mx, double my) {
        return spread < maxSpread() && mx >= bookX() + BOOK_W - 24 && mx < bookX() + BOOK_W - 6 && my >= bookY() + BOOK_H - 16 && my < bookY() + BOOK_H - 4;
    }

    /** The chapter whose pages are open (the left page's). */
    private int openChapter() {
        int p = spread * 2;
        return p < pages.size() ? pages.get(p).chapter() : 0;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int x = bookX(), y = bookY();
        // cover, pages, the spine's shadow
        g.fill(x - 5, y - 5, x + BOOK_W + 5, y + BOOK_H + 5, COVER_D);
        g.fill(x - 4, y - 4, x + BOOK_W + 4, y + BOOK_H + 4, COVER);
        g.fill(x, y, x + BOOK_W, y + BOOK_H, PAPER);
        g.fillGradient(x + BOOK_W / 2 - 8, y, x + BOOK_W / 2, y + BOOK_H, 0x00000000, 0x30000000);
        g.fillGradient(x + BOOK_W / 2, y, x + BOOK_W / 2 + 8, y + BOOK_H, 0x30000000, 0x00000000);
        g.fill(x + BOOK_W / 2, y, x + BOOK_W / 2 + 1, y + BOOK_H, 0x40000000);
        for (int side = 0; side < 2; side++) {
            int idx = spread * 2 + side;
            if (idx >= pages.size()) break;
            drawPage(g, pages.get(idx), idx, x + 12 + side * (BOOK_W / 2), y);
        }
        // page arrows
        if (spread > 0) g.drawString(font, "◀", x + 10, y + BOOK_H - 14, prevHover(mx, my) ? 0xFF6E8E3A : TITLE, false);
        if (spread < maxSpread()) g.drawString(font, "▶", x + BOOK_W - 18, y + BOOK_H - 14, nextHover(mx, my) ? 0xFF6E8E3A : TITLE, false);
        // chapter tabs
        int open = openChapter();
        for (int i = 0; i < CHAPTERS.length; i++) {
            int tx = tabX(), ty = tabY(i);
            boolean hover = mx >= tx && mx < tx + TAB_W && my >= ty && my < ty + TAB_H;
            boolean on = i == open || (spread * 2 + 1 < pages.size() && pages.get(spread * 2 + 1).chapter() == i);
            g.fill(tx, ty, tx + TAB_W, ty + TAB_H, on ? PAPER : hover ? 0xFF5E6E40 : 0xFF46532F);
            String name = font.plainSubstrByWidth(I18n.get("manual.modernarms.ch." + CHAPTERS[i]), TAB_W - 6);
            g.drawString(font, name, tx + 4, ty + 1, on ? INK : 0xFFE8E4D4, false);
        }
    }

    private void drawPage(GuiGraphics g, Page p, int idx, int px, int py) {
        int ty = py + TOP;
        if (p.first()) {
            Component t = Component.translatable("manual.modernarms.ch." + CHAPTERS[p.chapter()]).withStyle(s -> s.withBold(true));
            g.drawString(font, t, px, ty, TITLE, false);
            g.fill(px, ty + 11, px + PAGE_W, ty + 12, 0x603E5226);
            ty += 2 * LINE;
        } else {
            g.drawString(font, Component.translatable("manual.modernarms.ch." + CHAPTERS[p.chapter()]).withStyle(s -> s.withItalic(true)),
                    px, py + 4, 0xFF8A8470, false);
        }
        for (Line l : p.lines()) {
            if (l.image() != null) {
                int w = PAGE_W - 2, h = IMG_LINES * LINE - 2;
                g.fill(px - 1, ty - 1, px + w + 1, ty + h + 1, 0xFF4A4636);
                g.blit(l.image(), px, ty, w, h, 0, 0, 256, 144, 256, 144);
            } else if (!l.covered()) g.drawString(font, l.text(), px + l.indent(), ty, INK, false);
            ty += LINE;
        }
        String num = String.valueOf(idx + 1);
        g.drawString(font, num, px + PAGE_W / 2 - font.width(num) / 2, py + BOOK_H - 13, 0xFF8A8470, false);
    }

    private void flip(int to) {
        to = Mth.clamp(to, 0, maxSpread());
        if (to == spread) return;
        spread = lastSpread = to;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
    }

    /** Opens the spread that holds the first page of a chapter. */
    public void openChapter(int c) {
        flip(chapterPage[c] / 2);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            if (prevHover(mx, my)) {
                flip(spread - 1);
                return true;
            }
            if (nextHover(mx, my)) {
                flip(spread + 1);
                return true;
            }
            for (int i = 0; i < CHAPTERS.length; i++) {
                if (mx >= tabX() && mx < tabX() + TAB_W && my >= tabY(i) && my < tabY(i) + TAB_H) {
                    openChapter(i);
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy != 0) flip(spread + (sy < 0 ? 1 : -1));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            flip(spread + 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_PAGE_UP) {
            flip(spread - 1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    /** Pages laid out (for tests). */
    public int pageCount() {
        return pages.size();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
