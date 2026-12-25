package ru.custommusic.client;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PortableFileChoiceTest {
 @Test void callbacksCannotSurviveDeviceSwapLogoutOrAnotherSelection(){
    var gate=new PortableFileChoice();var first=UUID.randomUUID();var second=UUID.randomUUID();
    var ticket=gate.begin(first);assertFalse(gate.take(ticket,second));
    ticket=gate.begin(first);gate.cancel();assertFalse(gate.take(ticket,first));
    var old=gate.begin(first);var current=gate.begin(first);assertFalse(gate.take(old,first));
    assertTrue(gate.take(current,first));assertFalse(gate.take(current,first));
 }
 @Test void identityAndSlotAreCapturedAtClickNeverAfterSynchronization(){
    var id=UUID.randomUUID();var other=UUID.randomUUID();
    assertFalse(new PortableDeviceBinding(2,null).matches(2,id));
    var binding=new PortableDeviceBinding(2,id);
    assertTrue(binding.matches(2,id));assertFalse(binding.matches(3,id));
    assertFalse(binding.matches(2,other));assertFalse(binding.matches(40,id));
 }
}
