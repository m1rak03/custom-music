package ru.custommusic.client;

/** Logical list/preview geometry shares the existing map viewport, with space for both confirmation controls. */
final class NetworkTemplateLayout {
    private NetworkTemplateLayout(){}
    static int normalRows(int height){return Math.max(1,Math.min(12,(height-134-84)/21));}
    static int previewRows(int height){return Math.max(1,Math.min(10,(height-90-89)/40));}
    static int normalY(int index){return 84+index*21;}
    static int previewY(int index){return 89+index*40;}
}
