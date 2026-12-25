package ru.custommusic.client;
/** Select only an already-existing local picture. A station monitor does not create a relay viewer lease. */
final class StationPicturePolicy {
    enum Source { IDLE, VIDEO, PREVIEW }
    static Source choose(boolean pairedAndAllowed,boolean presenting,boolean videoApp,boolean localVideoReady,boolean localPreviewReady){
        if(!pairedAndAllowed||!presenting)return Source.IDLE;
        if(videoApp&&localVideoReady)return Source.VIDEO;
        return localPreviewReady?Source.PREVIEW:Source.IDLE;
    }
    static boolean crop(float u0,float v0,float u1,float v1,double aspect){
        return u0>=0&&v0>=0&&u1<=1&&v1<=1&&u1>u0&&v1>v0&&Double.isFinite(aspect)&&aspect>0;
    }
}
