package studio.tingye.reader;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PhotoText {
  private static final Pattern LETTER = Pattern.compile(
      "[\\p{IsLatin}\\p{IsCyrillic}]+(?:[-'][\\p{IsLatin}\\p{IsCyrillic}]+)*");
  private static final Pattern ENGLISH = Pattern.compile("[A-Za-z]+(?:[-'][A-Za-z]+)*");
  private static final Pattern RUSSIAN = Pattern.compile("[А-Яа-яЁё]+(?:-[А-Яа-яЁё]+)*");
  private static final Pattern RUSSIAN_FRAGMENT = Pattern.compile(
      "[А-Яа-яЁё]+(?:[- ,:;«»–—]+[А-Яа-яЁё]+)*[.!?]?");
  private static final Pattern SPACE = Pattern.compile("[ \\t]+");
  private static final Pattern HAN_SPACE = Pattern.compile("(?<=\\p{IsHan}) +(?=[\\p{IsHan}，。！？；：、])");

  final String text;
  final boolean fromImage;

  // Filter the suggestion list only. Leave the raw, selectable text intact.
  private static final Pattern LATIN_CLUTTER = Pattern.compile("[a-zA-Z]");
  private static final Pattern NUMBER_RUN = Pattern.compile("[0-9].*[0-9]");
  private static final Pattern HAN = Pattern.compile("[\\p{IsHan}]");
  private static final Pattern CYRILLIC_CONTEXT = Pattern.compile("[А-Яа-яЁё]{3,}");
  private static final Pattern SHORT_COMMON = Pattern.compile(
      "да|не|но|на|по|во|со|ко|до|из|от|об|за|то|он|мы|ты|вы|их|ей|её|ее|им|уж|ли|ну|бы|же|ни|ой|ах|эх|ох|ай|рф|ес|кг|км|мл|см|мм");
  final List<String> sentences = new ArrayList<>();
  final List<String> englishWords;
  final List<String> englishPhrases;
  final List<String> russianWords;

  PhotoText(String raw) { this(raw, false); }

  PhotoText(String raw, boolean image) {
    fromImage = image;
    text = raw == null ? "" : raw.replace("\r\n","\n").replace('\r','\n').replace("\f","").trim();
    LinkedHashMap<String,String> english = new LinkedHashMap<>();
    LinkedHashMap<String,String> phrases = new LinkedHashMap<>();
    LinkedHashSet<String> russian = new LinkedHashSet<>();
    for (String row : text.split("\n")) {
      String line = HAN_SPACE.matcher(row.trim()).replaceAll("");
      if (line.isEmpty()) continue;
      for (String sentence : line.split("(?<=[.!?。！？])\\s+")) {
        if (!sentence.trim().isEmpty()) sentences.add(sentence.trim());
      }
      String stripped = normalized(row);
      boolean latin = image && LATIN_CLUTTER.matcher(stripped).find();
      boolean status = image && NUMBER_RUN.matcher(stripped).find()
          && (latin || HAN.matcher(stripped).find()) && !CYRILLIC_CONTEXT.matcher(stripped).find();
      Matcher word = LETTER.matcher(stripped);
      ArrayList<String> run = new ArrayList<>();
      int previousEnd = -1;
      while (word.find()) {
        String token = word.group();
        if (previousEnd < 0 || !SPACE.matcher(stripped.substring(previousEnd, word.start())).matches()) {
          addPhrases(run, phrases);
          run.clear();
        }
        if (ENGLISH.matcher(token).matches()) {
          english.putIfAbsent(token.toLowerCase(Locale.ROOT), token);
          run.add(token);
        } else {
          addPhrases(run, phrases);
          run.clear();
          if (RUSSIAN.matcher(token).matches()) {
            String key = token.toLowerCase(Locale.ROOT);
            boolean icon = key.length() == 1 && (latin || status) && !"аивкосуяжбэ".contains(key);
            boolean shortLabel = key.length() == 2 && !SHORT_COMMON.matcher(key).matches()
                && (status || (latin && token.equals(token.toUpperCase(Locale.ROOT))));
            if (!icon && !shortLabel) russian.add(key);
          }
        }
        previousEnd = word.end();
      }
      addPhrases(run, phrases);
    }
    englishWords = new ArrayList<>(english.values());
    englishPhrases = new ArrayList<>(phrases.values());
    russianWords = new ArrayList<>(russian);
  }

  private static String normalized(String text) {
    return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC)
        .replace("́","").replace("\u00ad","").replace('‐','-').replace('‑','-').replace('’','\'');
  }

  private static void addPhrases(List<String> run, LinkedHashMap<String,String> out) {
    for (int at=0; at+1<run.size(); ) {
      int left = run.size()-at;
      int size = left==7 ? 4 : Math.min(left,6);
      String excerpt = String.join(" ",run.subList(at,at+size));
      out.putIfAbsent(excerpt.toLowerCase(Locale.ROOT),excerpt);
      at += size;
    }
  }

  static String russianSource(String sentence) {
    Matcher fragments = RUSSIAN_FRAGMENT.matcher(normalized(sentence));
    StringBuilder out = new StringBuilder();
    while (fragments.find()) {
      String piece = fragments.group();
      if (piece.length()<2) continue;
      if (out.length()>0) out.append(' ');
      out.append(piece);
    }
    return out.toString();
  }
}

