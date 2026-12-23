package com.whatsapp;
import android.app.Activity; import android.content.Intent; import android.os.*; import android.widget.*;
public class M extends Activity { TextView log; EditText e; String a="";
 protected void onCreate(Bundle b){super.onCreate(b);setContentView(R.layout.m);log=findViewById(R.id.log);e=findViewById(R.id.entry);
  findViewById(R.id.send).setOnClickListener(v->{android.util.Log.i("FALSO","ENVIADO a "+a+": "+e.getText());log.append("\n✔ "+a+": "+e.getText());e.setText("");});poner(getIntent());}
 protected void onNewIntent(Intent i){super.onNewIntent(i);poner(i);}
 void poner(Intent i){if(i.getData()!=null){a=i.getData().getLastPathSegment();String t=i.getData().getQueryParameter("text");new Handler().postDelayed(()->e.setText(t),1500);}}}
