package dev.utherhel.effectification.client.gui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A status line under a screen title. Only the short translated message is drawn; a technical
 * detail (the server's, in English) and anything cut off for width go into a tooltip shown while
 * the mouse is over the line, so nothing is lost and two languages never share one sentence.
 * Same code for every version: the screens draw the line, this class only builds it.
 */
final class StatusText {

    private Component message = Component.empty();
    /** First line of the tooltip when it differs from the message, or null. */
    private Component tooltipHead;
    private String detail = "";
    /** Invisible area over the drawn line; its tooltip is the whole text. */
    private StringWidget hover;
    private boolean tooltipStale = true;

    /** The hover area: add it to the screen in init(). Always the same widget, so a re-init never adds a stale one. */
    StringWidget hoverArea(Font font) {
        if (hover == null) {
            hover = new StringWidget(0, 0, 0, 10, Component.empty(), font);
            hover.visible = false;
        }
        return hover;
    }

    void set(Component message, Component tooltipHead, String detail) {
        this.message = message;
        this.tooltipHead = tooltipHead;
        this.detail = detail == null ? "" : detail;
        this.tooltipStale = true;
    }

    void clear() {
        set(Component.empty(), null, "");
    }

    boolean isEmpty() {
        return message.getString().isEmpty();
    }

    boolean isHovered() {
        return hover != null && hover.visible && hover.isHovered();
    }

    /** Hides the tooltip area while the line is not drawn. */
    void hide() {
        if (hover != null) hover.visible = false;
    }

    /**
     * The line to draw centred at (centerX, y), at most maxWidth wide; moves the tooltip area over it.
     * A line with a detail says so with a short hint.
     */
    Component line(Font font, int centerX, int y, int maxWidth) {
        boolean hasMore = !detail.isEmpty() || tooltipHead != null;
        MutableComponent full = message.copy();
        if (hasMore) {
            full.append(Component.translatable("gui.effectification.mappings.status.more").withStyle(ChatFormatting.GRAY));
        }
        Component shown = fit(font, full, maxWidth);
        if (hover != null) {
            int w = font.width(shown);
            hover.setX(centerX - w / 2);
            hover.setY(y - 1);
            hover.setWidth(w);
            hover.visible = hasMore || shown != full;
            if (hover.visible && tooltipStale) {
                hover.setTooltip(Tooltip.create(tooltipText()));
                tooltipStale = false;
            }
        }
        return shown;
    }

    private Component tooltipText() {
        MutableComponent text = Component.empty().append(message);
        if (tooltipHead != null) text = Component.empty().append(tooltipHead).append("\n").append(message);
        if (!detail.isEmpty()) text.append("\n").append(Component.literal(detail).withStyle(ChatFormatting.GRAY));
        return text;
    }

    /** The text cut to maxWidth pixels with "…", keeping its style. */
    static Component fit(Font font, Component text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String cut = font.plainSubstrByWidth(text.getString(), Math.max(0, maxWidth - font.width("…")));
        return Component.literal(cut + "…").withStyle(text.getStyle());
    }
}
