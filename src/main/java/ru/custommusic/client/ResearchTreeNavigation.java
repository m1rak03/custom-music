package ru.custommusic.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Local selection/paging only. No research completion, recipe authorization or ledger logic. */
final class ResearchTreeNavigation {
    static final int LEVELS = 5, ROWS = 6;
    static final int WIDTH = 384, HEIGHT = 266;
    record Entry(String id, int level) {
        Entry {
            if (id == null || id.isBlank() || level < 0 || level >= LEVELS) throw new IllegalArgumentException("Invalid research tree entry");
        }
    }
    enum Pane { OUTSIDE, MILESTONES, DETAILS }
    static final int LIST_X=8,LIST_W=145,DETAIL_X=159,DETAIL_W=217,PANEL_Y=77,PANEL_H=162;
    record Layout(float scale, int left, int top) {
        Pane paneAt(double pixelX,double pixelY){
            double x=pixelX/scale-left,y=pixelY/scale-top;
            if(y<PANEL_Y||y>=PANEL_Y+PANEL_H)return Pane.OUTSIDE;
            if(x>=LIST_X&&x<LIST_X+LIST_W)return Pane.MILESTONES;
            if(x>=DETAIL_X&&x<DETAIL_X+DETAIL_W)return Pane.DETAILS;
            return Pane.OUTSIDE;
        }
        static Layout fit(int width, int height) {return fit(width,height,100);}
        static Layout fit(int width,int height,int percent) {
            float scale=UiViewport.fit(Math.max(1,width-8),Math.max(1,height-8),WIDTH,HEIGHT,percent).scale();
            int left = ((int)(Math.max(1,width)/scale)-WIDTH)/2;
            int top = ((int)(Math.max(1,height)/scale)-HEIGHT)/2;
            return new Layout(scale,left,top);
        }
    }
    private List<Entry> all = List.of();
    private int level, page;
    private String selected;

    void bind(List<Entry> entries) {
        Objects.requireNonNull(entries);
        var ids = new HashSet<String>();
        for (Entry entry : entries) if (!ids.add(entry.id())) throw new IllegalArgumentException("Duplicate research tree entry");
        all = List.copyOf(entries);
        if (selected != null && reveal(selected)) return;
        selected = null;
        var current = levelEntries();
        page = Math.clamp(page, 0, lastPage(current.size(), ROWS));
        if (!current.isEmpty()) selected = current.get(page*ROWS).id();
    }

    int level() { return level; }
    int page() { return page; }
    String selected() { return selected; }
    List<Entry> levelEntries() {
        var result = new ArrayList<Entry>();
        for (Entry entry : all) if (entry.level() == level) result.add(entry);
        return List.copyOf(result);
    }
    List<Entry> visible() {
        var entries = levelEntries();
        int from = Math.min(entries.size(), page*ROWS);
        return entries.subList(from, Math.min(entries.size(), from+ROWS));
    }
    boolean chooseLevel(int next) {
        if (next < 0 || next >= LEVELS || next == level) return false;
        level = next; page = 0;
        var entries = levelEntries();
        selected = entries.isEmpty() ? null : entries.getFirst().id();
        return true;
    }
    boolean reveal(String id) {
        if (id == null) return false;
        Entry target = null;
        for (Entry e : all) if (e.id().equals(id)) { target=e; break; }
        if (target == null) return false;
        level = target.level();
        var entries = levelEntries();
        page = entries.indexOf(target)/ROWS;
        selected = id;
        return true;
    }
    boolean movePage(int delta) {
        var entries = levelEntries();
        int next = Math.clamp(page+Integer.signum(delta),0,lastPage(entries.size(),ROWS));
        if (page == next || entries.isEmpty()) return false;
        page = next; selected = entries.get(page*ROWS).id(); return true;
    }
    static int lastPage(int length,int rows) { return Math.max(0,(Math.max(0,length)-1)/Math.max(1,rows)); }
}
