package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** An explicit launcher; merely opening this panel never starts an application. */
final class RecentAppsScreen extends ScalableMenuScreen {
    private final RecentApplications history;
    private final Consumer<RecentApplications.App> launch;
    private final Runnable clearPending, close;
    private boolean all;
    private int page, left, top, panelWidth, panelHeight;

    RecentAppsScreen(RecentApplications history, Consumer<RecentApplications.App> launch, Runnable clearPending, Runnable close) {
        super(tr("title"));
        this.history = history;
        this.launch = launch;
        this.clearPending = clearPending;
        this.close = close;
    }

    private static Component tr(String key) { return Component.translatable("recentapps.custommusic." + key); }

    static Component label(RecentApplications.App app) {
        return Component.translatable(app == RecentApplications.App.GUIDE ? "item.custommusic.guide_book"
            : "computer.custommusic.app." + app.name().toLowerCase(Locale.ROOT));
    }

    private Button button(int x, int y, int w, Component text, Runnable action) {
        return addRenderableWidget(StudioUi.button(text, b -> action.run()).bounds(x, y, w, 20).build());
    }

    @Override protected void init() {fitViewport(346,264);
        panelWidth = Math.min(330, viewWidth() - 16);
        panelHeight = Math.min(252, viewHeight() - 12);
        left = (viewWidth() - panelWidth) / 2;
        top = (viewHeight() - panelHeight) / 2;
        int contentWidth = panelWidth - 24, half = (contentWidth - 4) / 2;
        button(left+12, top+28, half, tr("title"), () -> { all = false; page = 0; rebuildKeepingFocus(); }).active = all;
        button(left+16+half, top+28, contentWidth-half-4, tr("all"), () -> { all = true; page = 0; rebuildKeepingFocus(); }).active = !all;
        List<RecentApplications.App> rows = all ? List.of(RecentApplications.App.values()) : history.rows();
        int pageSize = Math.max(1, (panelHeight - 106) / 24);
        int lastPage = Math.max(0, (rows.size()-1) / pageSize);
        page = Math.clamp(page, 0, lastPage);
        for (int i=0; i<pageSize && page*pageSize+i<rows.size(); i++) {
            var app = rows.get(page*pageSize+i);
            var text = label(app);
            var appButton = button(left+12, top+52+i*24, contentWidth, text, () -> launch.accept(app));
            appButton.setTooltip(Tooltip.create(text));
        }
        button(left+12, top+panelHeight-50, half, Component.literal("←"), () -> { page--; rebuildKeepingFocus(); }).active = page > 0;
        button(left+16+half, top+panelHeight-50, contentWidth-half-4, Component.literal("→"), () -> { page++; rebuildKeepingFocus(); }).active = page < lastPage;
        var clear = button(left+12, top+panelHeight-26, half, tr("clear"), () -> { clearPending.run(); history.clear(); page=0; rebuildKeepingFocus(); });
        clear.active = !history.rows().isEmpty();
        clear.setTooltip(Tooltip.create(tr("clear")));
        button(left+16+half, top+panelHeight-26, contentWidth-half-4, Component.translatable("gui.done"), this::onClose);
    }

    @Override protected void renderScaled(GuiGraphics g, int mx, int my, float partial) {
        StudioUi.background(g, viewWidth(), viewHeight());
        DesktopUi.panel(g, left, top, panelWidth, panelHeight, DesktopUi.SURFACE);
        Component header = history.hasError() ? tr("storage_error") : title;
        g.fill(left+4,top+4,left+panelWidth-4,top+23,0xffe5d5c1);
        g.fill(left+4,top+22,left+panelWidth-4,top+23,DesktopUi.COPPER);
        StudioUi.label(g,font,header,left+12,top+11,panelWidth-24,history.hasError()?0xff974042:DesktopUi.INK);
        DesktopUi.panel(g,left+8,top+51,panelWidth-16,panelHeight-106,0xfff0e6d9);
        if (!all && history.rows().isEmpty()) {
            StudioUi.wrapLabel(g,font,tr("empty"),left+14,top+57,panelWidth-28,4,DesktopUi.MUTED);
        }
        for(var widget:renderables)widget.render(g,mx,my,partial);
    }

    @Override public void onClose() { close.run(); }
    @Override public boolean isPauseScreen() { return false; }
}
