package ru.custommusic.client;

/** Exact allowlist of local presentation/resource limits; no server/world, paths, URL or user content. */
record ClientSettingsSnapshot(int menuScale,int videoDecoders,int audioDecoders,int outputs,
                              int browserSurfaces,int textureWidth,int textureHeight) {
    ClientSettingsSnapshot {
        // Match the current NeoForge CLIENT spec ranges, including valid manually configured scale values.
        if(!range(menuScale,100,200)||!range(videoDecoders,1,32)||!range(audioDecoders,1,64)
                ||!range(outputs,1,128)||!range(browserSurfaces,1,32)
                ||!range(textureWidth,320,3840)||!range(textureHeight,180,2160))
            throw new IllegalArgumentException("Client setting outside allowed range");
    }
    private static boolean range(int value,int minimum,int maximum){return value>=minimum&&value<=maximum;}
    boolean sameLimits(ClientSettingsSnapshot other){
        return other!=null&&videoDecoders==other.videoDecoders&&audioDecoders==other.audioDecoders
            &&outputs==other.outputs&&browserSurfaces==other.browserSurfaces
            &&textureWidth==other.textureWidth&&textureHeight==other.textureHeight;
    }
    int[] values(){return new int[]{menuScale,videoDecoders,audioDecoders,outputs,browserSurfaces,textureWidth,textureHeight};}
}
