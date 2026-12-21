package studio.tingye.reader;

import android.content.SharedPreferences;
import android.text.InputFilter;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONObject;
import static studio.tingye.reader.PaperActivity.*;

/** Mandarin cues are optional mnemonics. Keep them separate from the phonetic transcription. */
final class MemoryCue {
  private MemoryCue(){}
  private static String scene(String key){
    switch(key){
      case "вода": return "瓦达 · 打水时瓦罐“哒”地碰到了井沿。";
      case "молоко":return "么拉科 · 牛奶盒上最后的 ко́ 读得最清楚。";
      case "собака":return "萨巴卡 · 小狗的名牌上挂着一张“巴卡”。";
      case "спасибо":return "斯帕西巴 · 接过别人递来的西瓜，先说谢谢。";
      case "привет":return "普里维特 · 看见朋友维特，先打声招呼。";
      case "город":return "戈勒特 · 想象你住在一座叫戈勒特的小城。";
      case "хлеб":return "赫列普 · 面包落桌，最后轻轻一声“噗”。";
      case "чай":return "柴 · 拾柴煮茶。";
      case "кошка":return "科什卡 · 猫爪卡在纸箱里。";
      case "кофе":return "科菲 · 咖啡馆的招牌。";
      case "мама":return "妈妈 · 两个 ма，重音在前。";
      case "папа":return "帕帕 · 爸爸拍了拍你的肩膀。";
      case "книга":return "克尼嘎 · 翻开一本旧书，书脊嘎吱一声。";
      case "зима":return "兹马 · 冬天，马蹄踩在雪上吱吱响。";
      case "пока":return "帕卡 · 挥手告别，把卡放回口袋。";
      case "рыба":return "雷巴 · 鱼在水中摆尾巴。";
      case "лампа":return "拉姆帕 · 拉一下灯绳，啪，灯亮了。";
      case "хорошо":return "哈拉绍 · 说“好”的时候把最后的 шо́ 读清楚。";
      case "метро":return "米特罗 · 到了地铁站，记住重音在 ро́。";
      case "музей":return "穆泽伊 · 到博物馆看一场木雕展。";
      case "билет":return "比列特 · 上列车前先比对车票。";
      case "такси":return "塔克西 · 和 taxi 一起记，重音在 си́。";
      case "сок":return "索克 · 口渴，想喝果汁。";
      case "дом":return "多姆 · 到家时咚咚敲门。";
      default:return "";
    }
  }
  static String cue(Lexicon.Word word,JSONObject record){
    String manual=scene(word.k);
    if(!manual.isEmpty())return manual;
    String ipa=record==null?"":record.optString("ipa");
    if(ipa.isEmpty())return SoundHint.forWord(word.ru);
    // Prefer attested pronunciation over spelling for unstressed vowels and final devoicing.
    StringBuilder ru=new StringBuilder();
    String symbols="aeiouɐəɛɪɨɵæʊʉɡʐʂɕɫjpbvgdzklmnrfstx";
    String letters="аэиоуааэиыёауугжшщлйпбвгдзклмнрфстх";
    for(int n=0;n<ipa.length();n++){
      char c=ipa.charAt(n);
      if(c=='/'){break;}
      if(c==' '){ru.append(' ');continue;}
      int index=symbols.indexOf(c);
      if(index>=0)ru.append(letters.charAt(index));
    }
    String guess=SoundHint.forWord(ru.toString().replace("тщ","ч").replace("тс","ц"));
    return guess.length()>0?guess:SoundHint.forWord(word.ru);
  }
  static void place(WordActivity a,LinearLayout host,Lexicon.Word word,boolean review){
    SharedPreferences prefs=a.getSharedPreferences("personal-sound",0);
    String key="word."+word.k;
    String suggestion=cue(word,a.lex.reviewEvidence.optJSONObject(word.k));
    if(suggestion.isEmpty())return;
    LinearLayout line=a.box(false);line.setGravity(Gravity.CENTER_VERTICAL);
    TextView hint=a.txt("",14,muted,false);
    a.wide(line,hint);
    TextView edit=a.txt("写联想",13,blue,true);
    edit.setGravity(Gravity.CENTER);edit.setMinHeight(a.dp(48));a.pad(edit,8,1,6,1);
    Runnable update=()->{
      String personal=prefs.getString(key,"");
      hint.setText(personal.isEmpty()?"谐音  ·  "+suggestion:"我的联想  ·  "+personal);
      edit.setText(personal.isEmpty()?"写联想":"编辑");
    };
    update.run();
    a.touchAction(edit,()->{
      EditText text=new EditText(a);
      text.setText(prefs.getString(key,""));text.setSelection(text.length());
      text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
      text.setHint("写个能让自己想起词义的画面");text.setTextSize(16);
      LinearLayout form=a.box(true);a.pad(form,18,3,18,5);
      a.add(form,a.txt("谐音仅供联想，发音以俄语录音为准。",14,muted,false),-2);
      a.add(form,text,-2);
      new FeedbackDialog(a).setTitle(word.ru).setView(form)
          .setPositiveButton("保存",(d,i)->{prefs.edit().putString(key,text.getText().toString().trim()).apply();update.run();})
          .setNeutralButton("恢复谐音",(d,i)->{prefs.edit().remove(key).apply();update.run();})
          .setNegativeButton("取消",null).show();
    });
    line.addView(edit);a.add(host,line,-2);
    if(!review)a.add(host,a.txt("只作联想，发音请听俄语录音。",12,muted,false),-2);
  }
}
