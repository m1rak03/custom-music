package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class NetworkTemplateLayoutTest {
    @Test void listsComparisonsAndConfirmStayInLogicalViewport(){
        for(int[] size:new int[][]{{1920,1080},{854,480},{640,360},{320,180},{176,112}}){
            var l=MediaNetworkMapViewState.Layout.fit(size[0],size[1]);int h=l.height();
            int rows=NetworkTemplateLayout.normalRows(h),compare=NetworkTemplateLayout.previewRows(h);
            assertTrue(rows>=1&&compare>=1);
            assertTrue(NetworkTemplateLayout.normalY(rows-1)+19<=h-134);
            assertTrue(NetworkTemplateLayout.previewY(compare-1)+38<=h-89);
            assertTrue(h-89+20<=h-55);assertTrue(h-55+20<=h-28);
            assertTrue((h-27+20)*l.scale()<=size[1]+1);
        }
    }
}
