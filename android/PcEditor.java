package com.woozam.glideudp;

import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.EditText;

// Leave the composing span to the selected Android keyboard. Only completed
// prefixes leave the editor, even when the IME edits several syllables at once.
final class PcEditor extends EditText {
 final Pad host;
 boolean internal;
 final Runnable drain=()->transfer(false);
 PcEditor(Pad activity){
  super(activity);host=activity;
  setSingleLine(true);
  setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  setImeOptions(EditorInfo.IME_ACTION_SEND|EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
  setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  setSaveEnabled(false);setTextSize(15);setTextColor(Pad.white);setHintTextColor(Pad.gray);
  setHint("PC 키보드 입력");setPadding(host.dp(14),0,host.dp(14),0);
  setBackground(host.box(Pad.panel,12,0));
  setOnEditorActionListener((v,id,event)->{
   if(event==null||event.getAction()==KeyEvent.ACTION_DOWN)enter();
   return true;
  });
  addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){}
   public void afterTextChanged(Editable e){if(!internal)schedule();}
  });
 }
 void schedule(){removeCallbacks(drain);post(drain);}
 void reset(){
  removeCallbacks(drain);internal=true;
  try{getText().clear();BaseInputConnection.removeComposingSpans(getText());}
  finally{internal=false;}
 }
 void transfer(boolean finish){
  removeCallbacks(drain);
  Editable e=getText();
  int n=finish?-1:BaseInputConnection.getComposingSpanStart(e);
  if(n<0)n=e.length();
  if(n==0)return;
  String text=e.subSequence(0,n).toString().replace("\r\n","\r").replace('\n','\r');
  internal=true;
  try{e.delete(0,n);if(finish)BaseInputConnection.removeComposingSpans(e);}
  finally{internal=false;}
  host.sendText(text);
 }
 void flush(){
  if(length()==0)return;
  transfer(true);
  if(hasFocus())getContext().getSystemService(InputMethodManager.class).restartInput(this);
 }
 void enter(){flush();host.sendText("\r");}
 boolean special(int code){
  if(code==KeyEvent.KEYCODE_DEL&&length()==0){host.sendText("\b");return true;}
  if(code==KeyEvent.KEYCODE_ENTER){enter();return true;}
  if(code==KeyEvent.KEYCODE_TAB){flush();host.sendText("\t");return true;}
  return false;
 }
 @Override public boolean onKeyDown(int code,KeyEvent event){
  return special(code)||super.onKeyDown(code,event);
 }
 @Override public InputConnection onCreateInputConnection(EditorInfo info){
  InputConnection base=super.onCreateInputConnection(info);
  if(base==null)return null;
  return new InputConnectionWrapper(base,false){
   @Override public boolean finishComposingText(){
    boolean ok=super.finishComposingText();schedule();return ok;
   }
   @Override public boolean deleteSurroundingText(int before,int after){
    if(before>0&&length()==0){host.sendText("\b");return true;}
    return super.deleteSurroundingText(before,after);
   }
   @Override public boolean deleteSurroundingTextInCodePoints(int before,int after){
    if(before>0&&length()==0){host.sendText("\b");return true;}
    return super.deleteSurroundingTextInCodePoints(before,after);
   }
  };
 }
}

