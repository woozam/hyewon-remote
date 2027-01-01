package com.woozam.glideudp;

// Retain only the current syllable locally. Completed syllables never need PC-side edits.
final class Hangul {
 static final String L="ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ", V="ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ", T=" ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ";
 static final String[] pairs={"ㅗㅏㅘ","ㅗㅐㅙ","ㅗㅣㅚ","ㅜㅓㅝ","ㅜㅔㅞ","ㅜㅣㅟ","ㅡㅣㅢ","ㄱㅅㄳ","ㄴㅈㄵ","ㄴㅎㄶ","ㄹㄱㄺ","ㄹㅁㄻ","ㄹㅂㄼ","ㄹㅅㄽ","ㄹㅌㄾ","ㄹㅍㄿ","ㄹㅎㅀ","ㅂㅅㅄ"};
 String raw="";
 static char join(String s){
  if(s.length()==1)return s.charAt(0);
  if(s.length()==2)for(String p:pairs)if(p.startsWith(s))return p.charAt(2);
  return 0;
 }
 static char syllable(String s){
  if(s.length()<2)return join(s);
  int l=L.indexOf(s.charAt(0));
  if(l<0)return join(s);
  int end=1;
  while(end<s.length()&&V.indexOf(s.charAt(end))>=0)end++;
  int v=V.indexOf(join(s.substring(1,end))),t=end==s.length()?0:T.indexOf(join(s.substring(end)));
  if(v<0||t<0)return 0;
  return (char)(0xac00+(l*21+v)*28+t);
 }
 String preview(){return raw.isEmpty()?"":String.valueOf(syllable(raw));}
 String flush(){String s=preview();raw="";return s;}
 void erase(){if(!raw.isEmpty())raw=raw.substring(0,raw.length()-1);}
 String add(char c){
  if(syllable(raw+c)!=0){raw+=c;return "";}
  int n=raw.length();
  if(n>=3&&V.indexOf(c)>=0&&L.indexOf(raw.charAt(n-1))>=0){
   String old=raw;raw=old.substring(n-1)+c;return String.valueOf(syllable(old.substring(0,n-1)));
  }
  String done=flush();raw+=c;return done;
 }
}
