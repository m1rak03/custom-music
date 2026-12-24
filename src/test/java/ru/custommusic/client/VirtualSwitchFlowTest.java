package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import ru.custommusic.VirtualSwitchNetwork.Operation;
import ru.custommusic.VirtualSwitchNetwork.Stage;

class VirtualSwitchFlowTest {
    @Test void confirmationOnlyAfterFreshServerPreview(){
        var f=new VirtualSwitchFlow();
        assertFalse(f.can(Operation.CONFIRM,0));
        assertTrue(f.begin(Operation.QUERY,0));
        assertFalse(f.can(Operation.QUERY,0));
        assertTrue(f.accept(Stage.RECEIVER,10,500));
        assertFalse(f.can(Operation.PREVIEW,501));
        assertFalse(f.can(Operation.CONFIRM,501));
        assertTrue(f.begin(Operation.RECEIVER,501));
        assertTrue(f.accept(Stage.SOURCE,11,600));
        assertFalse(f.can(Operation.CONFIRM,601));
        assertTrue(f.begin(Operation.PREVIEW,601));
        assertTrue(f.accept(Stage.PREVIEW,12,700));
        assertTrue(f.can(Operation.CONFIRM,701));
        assertTrue(f.begin(Operation.CONFIRM,701));
        assertFalse(f.can(Operation.CONFIRM,702));
        assertTrue(f.accept(Stage.APPLIED,0,800));
        assertFalse(f.can(Operation.CONFIRM,801));
    }
    @Test void unexpectedResponseAndRejectedPreviewCannotArmConfirm(){
        var f=new VirtualSwitchFlow();
        assertTrue(f.begin(Operation.QUERY,10));
        assertFalse(f.accept(Stage.PREVIEW,22,11));
        assertFalse(f.can(Operation.CONFIRM,12));
        assertTrue(f.begin(Operation.QUERY,13));
        assertTrue(f.accept(Stage.REJECTED,0,14));
        assertFalse(f.can(Operation.CONFIRM,15));
    }
    @Test void expiryAndDiscardClearConfirmation(){
        var f=new VirtualSwitchFlow();
        assertTrue(f.begin(Operation.QUERY,0));assertTrue(f.accept(Stage.RECEIVER,1,0));
        assertTrue(f.begin(Operation.RECEIVER,1));assertTrue(f.accept(Stage.SOURCE,2,2));
        assertTrue(f.begin(Operation.PREVIEW,3));assertTrue(f.accept(Stage.PREVIEW,3,4));
        assertFalse(f.can(Operation.CONFIRM,4+VirtualSwitchFlow.FRESH_MS));
        f.clear();assertFalse(f.can(Operation.CONFIRM,5));assertEquals(0,f.token());
    }
    @Test void explicitBackupAndClearModesCannotUsePrimaryOrSkipReview(){
        var f=new VirtualSwitchFlow();
        assertTrue(f.begin(Operation.QUERY_BACKUP,0));
        assertFalse(f.accept(ru.custommusic.VirtualSwitchNetwork.Mode.PRIMARY,Stage.RECEIVER,5,1));
        assertFalse(f.can(Operation.CONFIRM,2));
        assertTrue(f.begin(Operation.QUERY_CLEAR_BACKUP,3));
        assertTrue(f.accept(ru.custommusic.VirtualSwitchNetwork.Mode.CLEAR_BACKUP,Stage.RECEIVER,6,4));
        assertTrue(f.begin(Operation.RECEIVER,5));
        assertTrue(f.accept(ru.custommusic.VirtualSwitchNetwork.Mode.CLEAR_BACKUP,Stage.PREVIEW,7,6));
        assertTrue(f.can(Operation.CONFIRM,7));
        assertTrue(f.begin(Operation.CONFIRM,7));
        assertTrue(f.accept(ru.custommusic.VirtualSwitchNetwork.Mode.CLEAR_BACKUP,Stage.APPLIED,0,8));
        assertFalse(f.can(Operation.CONFIRM,9));
    }
}
