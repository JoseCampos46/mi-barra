package com.acapelagroup.android.tts;
import android.media.AudioFormat; import android.speech.tts.*; import android.util.Log; import java.util.*;
public class Voz extends TextToSpeechService {
  volatile boolean para;
  protected int onIsLanguageAvailable(String l,String c,String v){return "spa".equals(l)?TextToSpeech.LANG_AVAILABLE:TextToSpeech.LANG_NOT_SUPPORTED;}
  protected String[] onGetLanguage(){return new String[]{"spa","ESP",""};}
  protected int onLoadLanguage(String l,String c,String v){return onIsLanguageAvailable(l,c,v);}
  public List<Voice> onGetVoices(){return Arrays.asList(new Voice("Antonio22k_HQ",new Locale("spa","ESP"),400,200,false,new HashSet<String>()),new Voice("Maria22k_HQ",new Locale("spa","ESP"),400,200,false,new HashSet<String>()));}
  public int onIsValidVoiceName(String n){return TextToSpeech.SUCCESS;} public int onLoadVoice(String n){Log.i("VOZFALSA","voz "+n);return TextToSpeech.SUCCESS;}
  public String onGetDefaultVoiceNameFor(String l,String c,String v){return "Antonio22k_HQ";}
  protected void onStop(){para=true;}
  protected void onSynthesizeText(SynthesisRequest r, SynthesisCallback cb){ para=false; String t=String.valueOf(r.getCharSequenceText()); Log.i("VOZFALSA","dice ["+r.getVoiceName()+"] "+t);
    cb.start(16000,AudioFormat.ENCODING_PCM_16BIT,1); int n=16000*2*t.length()*30/1000; byte[] b=new byte[cb.getMaxBufferSize()]; for(int i=0;i<n&&!para;i+=b.length) if(cb.audioAvailable(b,0,b.length)!=TextToSpeech.SUCCESS) return; cb.done(); }
}
