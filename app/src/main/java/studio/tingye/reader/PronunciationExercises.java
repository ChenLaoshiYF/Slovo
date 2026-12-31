package studio.tingye.reader;

import java.util.LinkedHashMap;
import java.util.Map;

/** Teaching prompts use the transcription and audio of the same bundled dictionary entry. */
final class PronunciationExercises {
  enum Topic {
    STRESS("а́ · ˈ", "重音记在哪里", "重音", "俄文把重音符写在元音上方。音标把 ˈ 放在重读音节前面。", "вода", "а́", "Вот вода́.", "水在这儿。"),
    REDUCTION("ɐ · ə", "轻读的 о", "元音弱化", "硬辅音后，紧挨重读音节之前的 о 常读 [ɐ]。离重音更远时，常读得更短、更轻。", "молоко", "о", "Я пью молоко́.", "我喝牛奶。"),
    SOFT("t · tʲ", "辅音也分软硬", "辅音软化", "音标右上角的小 ʲ 表示软音。读辅音时，舌面同时向硬腭抬起。", "мать", "ть", "Э́то моя́ мать.", "这是我母亲。"),
    FINAL("p · t · k", "听清词尾", "词尾清化", "б、д、г 在单独读出的词末会清化。念到最后一个音时，留意声带有没有振动。", "хлеб", "б", "Вот хлеб.", "面包在这儿。"),
    VOWEL("i · ɨ", "分清 и 和 ы", "и 和 ы", "读 [i] 时舌面靠前。读 [ɨ] 时舌面的位置更靠后，嘴唇保持放松。", "сыр", "ы", "Я люблю́ сыр.", "我喜欢奶酪。"),
    HUSH("ʂ · ɕː", "分清两种嘘声", "ш 和 щ", "ш 常读硬音 [ʂ]。щ 常读软音 [ɕː]，持续时间也更长。", "машина", "ш", "Где моя́ маши́на?", "我的车在哪儿？");

    final String symbol, title, shortTitle, tip, example, focus, sentence, translation;
    Topic(String symbol, String title, String shortTitle, String tip, String example, String focus,
          String sentence, String translation) {
      this.symbol = symbol;
      this.title = title;
      this.shortTitle = shortTitle;
      this.tip = tip;
      this.example = example;
      this.focus = focus;
      this.sentence = sentence;
      this.translation = translation;
    }
  }

  static final class Item {
    final String word, prompt, answer, other, third, explanation;
    Item(String word,String prompt,String answer,String other,String third,String explanation) {
      this.word=word; this.prompt=prompt; this.answer=answer; this.other=other; this.third=third;
      this.explanation=explanation;
    }
  }

  static final Map<String,Item> items = new LinkedHashMap<>();
  static {
    add("вода", "第一个 о 在录音里怎么读？", "[ɐ]", "[o]", "[u]", "把第二个音节 да́ 读清楚，前面的 о 自然会弱下来。");
    add("молоко", "最前面的 о 在录音里怎么读？", "[ə]", "[o]", "[u]", "重音落在 ко́。开头那个 о 离重音最远，比第二个 о 更轻。");
    add("окно", "词尾重读的 о 怎么读？", "[o]", "[ə]", "[ɐ]", "两个 о 的写法一样。第一个轻读，结尾的 но́ 要读足。");
    add("слово", "词尾轻读的 о 对应哪个音标？", "[ə]", "[o]", "[u]", "重音在 сло́。词尾 во 的元音会弱化，轻轻收住。");
    add("нога", "第一个 о 对应哪个音标？", "[ɐ]", "[i]", "[o]", "重音在 га́。硬辅音 н 后的 о 在重音前一个音节弱化。");
    add("мир", "开头的 м 在这里怎么读？", "[mʲ]", "[m]", "[nʲ]", "м 在 и 前读成软音，同时抬起舌面。");
    add("мать", "词尾的 т 应该怎么读？", "[tʲ]", "[t]", "[d]", "末尾的 ь 让前面的 т 软化，ь 自己不单独发音。");
    add("билет", "开头的 б 对应哪个音标？", "[bʲ]", "[b]", "[p]", "这里的 б 是软辅音，音标在 b 右上方加了 ʲ。");
    add("хлеб", "词尾的 б 实际读哪个音？", "[p]", "[b]", "[f]", "单独读 хлеб 时，写在末尾的 б 会清化成 [p]。");
    add("друг", "词尾的 г 实际读哪个音？", "[k]", "[ɡ]", "[x]", "单独读 друг 时，词尾的 г 清化，听到的是 [k]。");
    add("город", "词尾的 д 实际读哪个音？", "[t]", "[d]", "[tʲ]", "这个词结尾写 д，单独念时清化成 [t]。");
    add("снег", "词尾的 г 实际读哪个音？", "[k]", "[ɡ]", "[kʲ]", "单独念 снег 时，词尾的 г 读清音 [k]。");
    add("сыр", "中间的 ы 对应哪个音标？", "[ɨ]", "[i]", "[u]", "先念硬辅音 с，再念 [ɨ]，舌面比读 [i] 时更靠后。");
    add("сын", "中间的 ы 应该怎么读？", "[ɨ]", "[i]", "[a]", "用 [ɨ] 把开头的 с 和结尾的 н 连起来。");
    add("машина", "中间的 ш 对应哪个音标？", "[ʂ]", "[ɕː]", "[s]", "ши 里虽然写 и，ш 仍然是硬辅音。听一听它和 щ 的区别。");
    add("нож", "结尾写 ж，实际听到哪个音？", "[ʂ]", "[ʐ]", "[ɕː]", "单独念 нож，词尾的 ж 清化，与 ш 的读音相同。");
    add("щетка", "开头的 щ 对应哪个音标？", "[ɕː]", "[ʂ]", "[s]", "读 щётка 时舌面抬起，多留一会儿摩擦声。音标里的 ː 表示音较长。");
    add("щенок", "开头是哪个擦音？", "[ɕː]", "[ʂ]", "[ʐ]", "щено́к 的 щ 是长的软辅音。把它和 маши́на 中的 ш 对照听。");
  }

  private static void add(String word,String prompt,String answer,String other,String third,String explanation) {
    items.put(word,new Item(word,prompt,answer,other,third,explanation));
  }

  private PronunciationExercises() {}
}
