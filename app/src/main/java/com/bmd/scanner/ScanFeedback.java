package com.bmd.scanner;

import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Handler;
import android.os.SystemClock;

/** Spaces successful scan signals so multiple codes do not overwrite one pulse. */
final class ScanFeedback {
    // One short sample shared by all scanners. Calls and load callbacks run on the UI thread.
    private static SoundPool sounds;
    private static int sample;

    static void signal(android.view.View view){
        android.content.SharedPreferences prefs=view.getContext().getSharedPreferences("MainActivity",0);
        if(prefs.getBoolean("vibrateAfterScan",true)){
            view.performHapticFeedback(android.os.Build.VERSION.SDK_INT>=30
                ? android.view.HapticFeedbackConstants.CONFIRM : android.view.HapticFeedbackConstants.CLOCK_TICK);
        }
        if(!prefs.getBoolean("soundAfterScan",true))return;
        try{
            if(sounds==null){
                sounds=new SoundPool.Builder().setMaxStreams(1)
                    .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
                sounds.setOnLoadCompleteListener((pool,id,status)->{
                    if(status!=0){resetSound();return;}
                    sample=id;
                    if(prefs.getBoolean("soundAfterScan",true))playSound();
                });
                if(sounds.load(view.getContext(),R.raw.scan_double,1)==0)resetSound();
            }else if(sample!=0)playSound();
        }catch(RuntimeException e){
            resetSound();
            android.util.Log.w("ScanFeedback","Scan tone unavailable",e);
        }
    }

    private static void playSound(){
        if(sounds.play(sample,1f,1f,1,0,1f)==0)
            android.util.Log.w("ScanFeedback","Scan sound did not start");
    }

    private static void resetSound(){
        if(sounds!=null)sounds.release();
        sounds=null;
        sample=0;
    }

    private final Handler handler;
    private final Runnable pulse;
    private final Object token=new Object();
    private boolean enabled=true;
    private long nextPulse;
    ScanFeedback(Handler handler,Runnable pulse){this.handler=handler;this.pulse=pulse;}
    void setEnabled(boolean enabled){this.enabled=enabled;if(!enabled)cancel();}
    void success(){
        if(!enabled)return;
        long when=Math.max(SystemClock.uptimeMillis(),nextPulse);nextPulse=when+260;
        handler.postAtTime(()->{if(enabled)pulse.run();},token,when);
    }
    void cancel(){handler.removeCallbacksAndMessages(token);nextPulse=0;}
}
