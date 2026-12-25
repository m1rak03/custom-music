package ru.custommusic;

import java.util.Optional;
import java.util.UUID;

/** Correlate READs within the existing bounded text fields; legacy requests
 * retain their old formats. No codec field or payload registration change. */
public final class StorageReadProtocol {
    private StorageReadProtocol() {}

    public record Query(UUID nonce, int maxBytes) {
        public String reply(String body) {
            return nonce==null ? body : "read:"+nonce+"|"+body;
        }
    }

    public static String request(UUID nonce, boolean metadataOnly) {
        return (metadataOnly?"metadata:":"range256:")+nonce;
    }

    public static Query parse(String text) {
        if ("metadata".equals(text)) return new Query(null,0);
        if ("range256".equals(text)) return new Query(null,262144);
        if (text.startsWith("metadata:")||text.startsWith("range256:")) {
            boolean metadata=text.startsWith("metadata:");
            String raw=text.substring(text.indexOf(':')+1);
            UUID nonce=UUID.fromString(raw);
            if (!nonce.toString().equals(raw)) throw new IllegalArgumentException("Invalid READ nonce");
            return new Query(nonce,metadata?0:262144);
        }
        return new Query(null,32768);
    }

    /** Never fall back to a file/offset-only match on an ambiguous old reply. */
    public static Optional<String> body(UUID nonce,String text) {
        String prefix="read:"+nonce+"|";
        return text.startsWith(prefix)?Optional.of(text.substring(prefix.length())):Optional.empty();
    }
}
