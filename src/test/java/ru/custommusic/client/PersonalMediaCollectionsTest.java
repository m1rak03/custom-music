package ru.custommusic.client;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PersonalMediaCollectionsTest {
    @TempDir Path root;
    private Path file(){return root.resolve("scope").resolve("collections.json");}
    private static UUID id(int number){return new UUID(1,number);}
    private static JsonArray array(JsonElement... rows){var result=new JsonArray();for(var row:rows)result.add(row);return result;}
    private static JsonObject group(UUID id,String name,JsonElement items){
        var row=new JsonObject();row.addProperty("id",id.toString());row.addProperty("name",name);row.add("items",items);return row;
    }
    private static JsonObject position(UUID id,JsonElement value){
        var row=new JsonObject();row.addProperty("asset",id.toString());row.add("positionMs",value);return row;
    }

    @Test void cleanMissingFileDoesNotCreateAnyDirectoriesOrWrite(){
        Path file=file();
        var model=new PersonalMediaCollections(file);
        assertTrue(model.collections().isEmpty());assertTrue(model.favorites().isEmpty());
        assertTrue(model.resumeAssets().isEmpty());assertFalse(model.dirty());
        assertEquals(0,model.position(id(1)));
        assertTrue(model.save());assertFalse(Files.exists(file.getParent()));
    }

    @Test void roundTripPreservesOrderedCollectionsFavoritesAndRecentPositions()throws Exception{
        Path file=file();var model=new PersonalMediaCollections(file);
        UUID first=model.create("  Моя подборка  "),second=model.create("Films");
        assertNotNull(first);assertNotNull(second);assertNotEquals(first,second);
        assertTrue(model.add(first,id(2)));assertTrue(model.add(first,id(1)));assertTrue(model.add(second,id(1)));
        assertTrue(model.setFavorite(id(3),true));assertTrue(model.setFavorite(id(1),true));
        model.remember(id(2),1500);model.remember(id(1),4400);model.remember(id(3),8000);
        assertTrue(model.dirty());assertTrue(model.save());assertFalse(model.dirty());
        var restored=new PersonalMediaCollections(file);
        assertEquals(List.of(new PersonalMediaCollections.Collection(first,"Моя подборка"),
            new PersonalMediaCollections.Collection(second,"Films")),restored.collections());
        assertEquals(List.of(id(2),id(1)),restored.items(first));
        assertEquals(List.of(id(1)),restored.items(second));
        assertEquals(List.of(id(3),id(1)),restored.favorites());assertTrue(restored.isFavorite(id(3)));
        assertEquals(List.of(id(3),id(1),id(2)),restored.resumeAssets());assertEquals(4400,restored.position(id(1)));
        assertFalse(restored.dirty());
        var json=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals(Set.of("version","collections","favorites","resume"),json.keySet());
        assertEquals(Set.of("id","name","items"),json.getAsJsonArray("collections").get(0).getAsJsonObject().keySet());
        assertEquals(Set.of("asset","positionMs"),json.getAsJsonArray("resume").get(0).getAsJsonObject().keySet());
        assertThrows(UnsupportedOperationException.class,()->restored.collections().clear());
        assertThrows(UnsupportedOperationException.class,()->restored.items(first).add(id(9)));
        assertThrows(UnsupportedOperationException.class,()->restored.favorites().clear());
        assertThrows(UnsupportedOperationException.class,()->restored.resumeAssets().clear());
    }

    @Test void rejectsUnsafeDuplicateAndOverlongNamesAndDoesNotDirtyOnNoOps(){
        var model=new PersonalMediaCollections(file());
        for(String invalid:Arrays.asList(null,"","   ",".","..","name/part","name\\part","x:y","x|z","a\n","x\u202Etxt","a".repeat(41)))
            assertNull(model.create(invalid),String.valueOf(invalid));
        assertFalse(model.dirty());
        UUID a=model.create(" Cafe\u0301 "),b=model.create("Other");
        assertNotNull(a);assertNotNull(b);assertNull(model.create("CAFÉ"));
        assertEquals("Café",model.collections().get(0).name());
        assertNull(model.create("other"));assertFalse(model.rename(b,"Café"));
        assertFalse(model.rename(id(999),"Missing"));
        assertTrue(model.save());assertFalse(model.dirty());
        assertTrue(model.rename(a," Café "));assertFalse(model.dirty());
        assertTrue(model.rename(a,"CAFÉ"));assertTrue(model.dirty());
        assertTrue(model.save());assertTrue(model.delete(a));assertFalse(model.delete(a));
        assertEquals(List.of(new PersonalMediaCollections.Collection(b,"Other")),model.collections());
    }

    @Test void limitsAndIndependentLocalMembership(){
        var model=new PersonalMediaCollections(file());
        var zero=new UUID(0,0);
        UUID first=model.create("Collection 0");assertNotNull(first);
        for(int i=1;i<PersonalMediaCollections.MAX_COLLECTIONS;i++)assertNotNull(model.create("Collection "+i));
        assertNull(model.create("Too many"));
        assertFalse(model.add(null,id(1)));assertFalse(model.add(first,null));assertFalse(model.add(first,zero));
        for(int i=0;i<PersonalMediaCollections.MAX_ITEMS;i++){
            assertTrue(model.add(first,id(i)));assertTrue(model.setFavorite(id(i),true));
        }
        assertFalse(model.add(first,id(999)));assertFalse(model.setFavorite(id(999),true));
        assertFalse(model.add(first,id(1)));assertTrue(model.setFavorite(id(1),true));assertFalse(model.setFavorite(zero,true));
        assertEquals(32,model.items(first).size());assertEquals(32,model.favorites().size());
        model.remember(id(1),42);
        assertTrue(model.remove(first,id(1)));assertFalse(model.remove(first,id(1)));assertTrue(model.add(first,id(999)));
        assertTrue(model.setFavorite(id(2),false));assertTrue(model.setFavorite(id(999),true));
        assertTrue(model.delete(first));
        assertTrue(model.isFavorite(id(1)));assertEquals(42,model.position(id(1)));assertTrue(model.items(first).isEmpty());
        assertNotNull(model.create("Replacement"));
    }

    @Test void resumeHistoryClampsKeepsMruAndEvictsOldest()throws Exception{
        var model=new PersonalMediaCollections(file());
        model.remember(null,12);model.remember(new UUID(0,0),12);model.remember(id(0),0);model.remember(id(0),-1);
        assertFalse(model.dirty());
        for(int i=0;i<PersonalMediaCollections.MAX_RESUME_ITEMS+1;i++)model.remember(id(i),i+1);
        assertEquals(0,model.position(id(0)));assertEquals(2,model.position(id(1)));
        assertEquals(32,model.resumeAssets().size());assertEquals(id(128),model.resumeAssets().getFirst());
        model.remember(id(1),Long.MAX_VALUE);
        assertEquals(PersonalMediaCollections.MAX_POSITION,model.position(id(1)));assertEquals(id(1),model.resumeAssets().getFirst());
        model.remember(id(1),0);assertEquals(PersonalMediaCollections.MAX_POSITION,model.position(id(1)));
        assertTrue(model.save());model.remember(id(1),Long.MAX_VALUE);assertFalse(model.dirty());
        var restored=new PersonalMediaCollections(file());assertEquals(model.resumeAssets(),restored.resumeAssets());
        assertEquals(PersonalMediaCollections.MAX_POSITION,restored.position(id(1)));assertEquals(129,restored.position(id(128)));
        restored.clearPosition(id(1));assertEquals(0,restored.position(id(1)));assertFalse(restored.resumeAssets().contains(id(1)));
        assertTrue(restored.save());restored.clearPosition(id(1));assertFalse(restored.dirty());
    }

    @Test void malformedRowsSalvageIndependentlyWithoutRewritingUntilMutation()throws Exception{
        Path file=file();Files.createDirectories(file.getParent());
        var document=new JsonObject();document.addProperty("version",1);
        var malformed=new JsonObject();malformed.addProperty("id","1-1-1-1-1");malformed.addProperty("name","bad id");
        var groups=array(JsonNull.INSTANCE,
            group(id(10)," Good ",array(new JsonPrimitive(id(1).toString()),new JsonPrimitive("https://example.invalid/secret"),
                new JsonPrimitive(id(1).toString()),new JsonPrimitive(id(2).toString()),new JsonObject())),
            malformed,group(id(12),"good",array()),group(id(10),"Duplicate ID",array()),
            group(id(13),"bad/path",array()),group(id(14),"Second",new JsonPrimitive("wrong list")));
        document.add("collections",groups);
        document.add("favorites",array(JsonNull.INSTANCE,new JsonPrimitive(id(3).toString()),new JsonPrimitive("1-1-1-1-1"),
            new JsonPrimitive(id(3).toString()),new JsonPrimitive(id(5).toString()),new JsonPrimitive(new UUID(0,0).toString())));
        document.add("resume",array(position(id(1),new JsonPrimitive(321)),position(id(2),new JsonPrimitive(-3)),
            position(id(3),new JsonPrimitive("5")),position(id(4),new JsonPrimitive(1.5)),
            position(id(5),new JsonPrimitive(999)),position(id(1),new JsonPrimitive(345)),JsonNull.INSTANCE));
        String original=document.toString();Files.writeString(file,original);
        var model=new PersonalMediaCollections(file);
        assertEquals(List.of(new PersonalMediaCollections.Collection(id(10),"Good"),new PersonalMediaCollections.Collection(id(14),"Second")),model.collections());
        assertEquals(List.of(id(1),id(2)),model.items(id(10)));assertTrue(model.items(id(14)).isEmpty());
        assertEquals(List.of(id(3),id(5)),model.favorites());
        assertEquals(List.of(id(1),id(5)),model.resumeAssets());assertEquals(345,model.position(id(1)));assertEquals(0,model.position(id(4)));
        assertFalse(model.dirty());assertTrue(model.save());assertEquals(original,Files.readString(file));
        assertTrue(model.add(id(14),id(6)));assertTrue(model.save());
        assertFalse(Files.readString(file).contains("https://"));assertEquals(List.of(id(6)),new PersonalMediaCollections(file).items(id(14)));
    }

    @Test void malformedOversizedAndUnknownVersionFilesAreNotSilentlyRewritten()throws Exception{
        Path file=file();Files.createDirectories(file.getParent());
        PersonalMediaCollections last=null;
        for(String unreadable:List.of("{","[]","{\"collections\":[]}","{\"version\":2,\"collections\":[]}","x".repeat(64*1024+1),
                "[".repeat(25000)+"]".repeat(25000))){
            Files.writeString(file,unreadable);var model=new PersonalMediaCollections(file);
            assertTrue(model.collections().isEmpty());assertFalse(model.dirty());assertTrue(model.save());
            assertEquals(unreadable,Files.readString(file));
            assertNotNull(model.create("New"));assertTrue(model.dirty());
            assertFalse(model.save(),"Do not replace an unreadable or unsupported existing document");
            assertEquals(unreadable,Files.readString(file));last=model;
        }
        Files.delete(file);assertNotNull(last);assertTrue(last.save());
        assertEquals("New",new PersonalMediaCollections(file).collections().getFirst().name());
    }

    @Test void validOversizedRowListsAreCappedDuringLoad()throws Exception{
        Path file=file();Files.createDirectories(file.getParent());
        var groups=new JsonArray();var favoriteRows=new JsonArray();var resume=new JsonArray();
        for(int i=0;i<20;i++){
            var items=new JsonArray();for(int j=0;j<36;j++)items.add(id(i*100+j).toString());
            groups.add(group(id(3000+i),"Group "+i,items));
        }
        for(int i=0;i<36;i++)favoriteRows.add(id(i).toString());
        for(int i=0;i<140;i++)resume.add(position(id(4000+i),new JsonPrimitive(Long.MAX_VALUE)));
        var document=new JsonObject();document.addProperty("version",1);
        document.add("collections",groups);document.add("favorites",favoriteRows);document.add("resume",resume);
        String original=document.toString();Files.writeString(file,original);assertTrue(Files.size(file)<64*1024);
        var model=new PersonalMediaCollections(file);
        assertEquals(16,model.collections().size());assertEquals(32,model.items(id(3000)).size());
        assertEquals(32,model.favorites().size());assertEquals(32,model.resumeAssets().size());
        assertEquals(0,model.position(id(4000)));assertEquals(PersonalMediaCollections.MAX_POSITION,model.position(id(4012)));
        assertEquals(id(4139),model.resumeAssets().getFirst());assertFalse(model.dirty());assertTrue(model.save());
        assertEquals(original,Files.readString(file));
    }

    @Test void failedWriteRetainsDirtyStateAndCanRetry()throws Exception{
        Path file=file();Files.createDirectories(file);
        var model=new PersonalMediaCollections(file);UUID collection=model.create("Retry");
        assertFalse(model.save());assertTrue(model.dirty());assertTrue(Files.isDirectory(file));
        Files.delete(file);
        assertTrue(model.save());assertFalse(model.dirty());
        assertEquals(collection,new PersonalMediaCollections(file).collections().getFirst().id());
        try(var files=Files.list(file.getParent())){assertEquals(List.of(file),files.toList());}
    }

    @Test void symlinkTargetIsNeverReadOrOverwrittenAndPriorBytesSurvive()throws Exception{
        Path file=file();var model=new PersonalMediaCollections(file);UUID collection=model.create("Original");
        assertNotNull(collection);assertTrue(model.save());
        Path original=file.resolveSibling("original.json");Files.move(file,original);
        String before=Files.readString(original);
        try{Files.createSymbolicLink(file,original);}catch(IOException|UnsupportedOperationException|SecurityException noSymlink){assumeTrue(false,"Symbolic links unavailable");}
        assertTrue(new PersonalMediaCollections(file).collections().isEmpty());
        assertTrue(model.rename(collection,"Changed"));assertTrue(model.dirty());
        assertFalse(model.save());assertTrue(model.dirty());
        assertEquals(before,Files.readString(original));assertTrue(Files.isSymbolicLink(file));
        Files.delete(file);Files.move(original,file);
        assertTrue(model.save());assertEquals("Changed",new PersonalMediaCollections(file).collections().getFirst().name());
    }

    @Test void maximumLegitimateUnicodeModelFitsTheJsonBound()throws Exception{
        var model=new PersonalMediaCollections(file());
        for(int i=0;i<PersonalMediaCollections.MAX_COLLECTIONS;i++){
            UUID collection=model.create("😀".repeat(38)+String.format(Locale.ROOT,"%02d",i));assertNotNull(collection);
            for(int j=0;j<PersonalMediaCollections.MAX_ITEMS;j++)assertTrue(model.add(collection,id(i*100+j)));
        }
        for(int i=0;i<PersonalMediaCollections.MAX_FAVORITES;i++)assertTrue(model.setFavorite(id(1000+i),true));
        for(int i=0;i<PersonalMediaCollections.MAX_RESUME_ITEMS;i++)model.remember(id(2000+i),Long.MAX_VALUE);
        assertTrue(model.save());assertTrue(Files.size(file())<=64*1024);
        var restored=new PersonalMediaCollections(file());
        assertEquals(PersonalMediaCollections.MAX_COLLECTIONS,restored.collections().size());
        for(var collection:restored.collections())assertEquals(PersonalMediaCollections.MAX_ITEMS,restored.items(collection.id()).size());
        assertEquals(PersonalMediaCollections.MAX_FAVORITES,restored.favorites().size());
        assertEquals(PersonalMediaCollections.MAX_POSITION,restored.position(id(2000)));
        assertEquals(PersonalMediaCollections.MAX_RESUME_VISIBLE,restored.resumeAssets().size());
    }
}
