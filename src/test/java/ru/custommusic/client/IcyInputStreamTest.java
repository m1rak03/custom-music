package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class IcyInputStreamTest {
    @Test void stripsMetadataAcrossBufferBoundaries() throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();bytes.write("ABCD".getBytes());bytes.write(1);
        bytes.write("StreamTitle='X';".getBytes()); // exactly 16 metadata bytes
        bytes.write("EFGH".getBytes());bytes.write(0);bytes.write("IJKL".getBytes());
        List<String> titles=new ArrayList<>();
        try(IcyInputStream in=new IcyInputStream(new ByteArrayInputStream(bytes.toByteArray()),4,titles::add)) {
            ByteArrayOutputStream audio=new ByteArrayOutputStream();byte[] block=new byte[3];int n;
            while((n=in.read(block))!=-1)audio.write(block,0,n);
            assertEquals("ABCDEFGHIJKL",audio.toString(StandardCharsets.UTF_8));
            assertEquals(List.of("StreamTitle='X';"),titles);
        }
    }
    @Test void supportsSingleByteReadsAndZeroLengthRead() throws Exception {
        try(IcyInputStream in=new IcyInputStream(new ByteArrayInputStream(new byte[]{1,2,0,3,4}),2,null)) {
            assertEquals(0,in.read(new byte[0]));assertEquals(1,in.read());assertEquals(2,in.read());assertEquals(3,in.read());assertEquals(4,in.read());assertEquals(-1,in.read());
        }
    }
    @Test void skipConsumesAudioRatherThanMetadata() throws Exception {
        try(IcyInputStream in=new IcyInputStream(new ByteArrayInputStream(new byte[]{1,2,0,3,4,0,5}),2,null)) {
            assertEquals(4,in.skip(4));assertEquals(5,in.read());
        }
    }
    @Test void rejectsTruncatedMetadata() throws Exception {
        try(IcyInputStream in=new IcyInputStream(new ByteArrayInputStream(new byte[]{1,1,99}),1,null)) {
            assertEquals(1,in.read());assertThrows(EOFException.class,in::read);
        }
    }
    @Test void validatesIntervalAndArrayBounds() throws Exception {
        assertThrows(IllegalArgumentException.class,()->new IcyInputStream(InputStream.nullInputStream(),0,null));
        try(IcyInputStream in=new IcyInputStream(InputStream.nullInputStream(),1,null)){assertThrows(IndexOutOfBoundsException.class,()->in.read(new byte[1],1,1));assertFalse(in.markSupported());}
    }
}
