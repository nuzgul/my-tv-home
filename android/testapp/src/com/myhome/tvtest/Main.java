package com.myhome.tvtest;
import android.app.Activity; import android.os.Bundle; import android.widget.TextView; import android.view.Gravity; import android.view.KeyEvent;
public class Main extends Activity {
  TextView t;
  @Override protected void onCreate(Bundle b){ super.onCreate(b);
    t=new TextView(this); t.setText("TV HOME TEST APP\nPress any remote key; BACK to exit"); t.setTextSize(40); t.setGravity(Gravity.CENTER); t.setBackgroundColor(0xFF102030); t.setTextColor(0xFFFFFFFF); setContentView(t);}
  @Override public boolean onKeyDown(int k, KeyEvent e){ if(k!=KeyEvent.KEYCODE_BACK){ t.setText("TV HOME TEST APP\nKey: "+KeyEvent.keyCodeToString(k)); return true;} return super.onKeyDown(k,e);} 
}
