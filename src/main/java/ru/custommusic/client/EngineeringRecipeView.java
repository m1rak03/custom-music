package ru.custommusic.client;

import java.util.List;

/** Local recipe-page selection. The actual recipe and debit remain server-owned. */
final class EngineeringRecipeView {
    static final int ROWS=5;
    static final int PREV_X=8, NEXT_X=64, ARROW_WIDTH=20, COUNTER_CENTER=46, COUNTER_WIDTH=32;
    private List<Integer> filtered=List.of();
    private int page,requested=-1;

    void bind(List<Integer> indices){filtered=List.copyOf(indices);page=Math.clamp(page,0,pageCount()-1);}
    void firstPage(){page=0;}
    void movePage(int delta){page=Math.clamp(page+Integer.signum(delta),0,pageCount()-1);}
    int page(){return page;}
    int pageCount(){return Math.max(1,1+(filtered.size()-1)/ROWS);}
    String counter(){return (page+1)+"/"+pageCount();}
    boolean isEmpty(){return filtered.isEmpty();}
    boolean hasPrevious(){return page>0;}
    boolean hasNext(){return page+1<pageCount();}
    int row(int i){int at=page*ROWS+i;return i>=0&&i<ROWS&&at<filtered.size()?filtered.get(at):-1;}
    private boolean visible(int index){
        if(index<0)return false;
        for(int row=0;row<ROWS;row++)if(row(row)==index)return true;
        return false;
    }
    boolean request(int index){
        if(!visible(index))return false;
        requested=index;return true;
    }
    /** Return a new selection request when navigating away from the last intended selection.
     * An already-acknowledged older index still needs an explicit request if another is pending. */
    int chooseVisible(int acknowledged){
        if(visible(requested))return -1;
        int target=visible(acknowledged)?acknowledged:row(0);
        if(target<0)return -1;
        boolean previousRequest=requested>=0;
        requested=target;
        return previousRequest||target!=acknowledged?target:-1;
    }
    /** Never render or craft a hidden/unacknowledged recipe. */
    int displayedIndex(int acknowledged){
        return visible(acknowledged)&&(requested<0||requested==acknowledged)?acknowledged:-1;
    }
}
