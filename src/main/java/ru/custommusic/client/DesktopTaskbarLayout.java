package ru.custommusic.client;

/** The app slots never overlap power, recent apps, guide, or the desktop editor. */
record DesktopTaskbarLayout(int first, int count, int start, int slotWidth, int page,
                            boolean paged, int previousX, int nextX, boolean hasNext) {
    int end() { return start+slotWidth*count; }

    static DesktopTaskbarLayout calculate(int width, int appCount, int requestedPage) {
        int start=75, right=width-86, available=right-start;
        if (appCount<=0 || available<22)
            return new DesktopTaskbarLayout(0,0,start,0,0,false,0,0,false);
        if (available/appCount>=22)
            return new DesktopTaskbarLayout(0,appCount,start,Math.min(34,available/appCount),0,false,0,0,false);
        int slots=(available-40)/22;
        if (slots<1) return new DesktopTaskbarLayout(0,0,start,0,0,false,0,0,false);
        int last=(appCount-1)/slots;
        int page=Math.clamp(requestedPage,0,last), first=page*slots;
        return new DesktopTaskbarLayout(first,Math.min(slots,appCount-first),start+20,
            Math.min(34,(available-40)/slots),page,true,start,right-18,page<last);
    }
}
