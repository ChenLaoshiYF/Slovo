package studio.tingye.reader;

import java.text.Normalizer;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Exact bilingual sentence retrieval shared by manual translation and OCR. */
final class SentenceMemory {
  private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");
  private static final Pattern BOUNDARY = Pattern.compile(
      "(?<=[.!?。！？])[\\s\\p{Z}]+(?=[\\p{L}«“])|(?<=[.。！？!?])(?=[\\u3400-\\u9fff])");
  private static final Pattern RUSSIAN_QUESTION = Pattern.compile(
      "^(?:кто|что|как|где|куда|откуда|почему|зачем|когда|сколько|чей)(?!\\p{L})"
          + "|(?<!\\p{L})ли(?!\\p{L})");
  private static final Pattern CHINESE_QUESTION = Pattern.compile(
      "([吗嗎呢]$|哪[里裡儿兒]|怎[么麼]|[谁誰]|什[么麼]|多少)");

  static String key(String raw, boolean chinese) {
    String text = Normalizer.normalize(raw, Normalizer.Form.NFC)
        .replace('？','?').replace('！','!').replace('。','.');
    if (!chinese) text = text.toLowerCase(Locale.ROOT).replace("\u0301","");
    text = SPACES.matcher(text).replaceAll(" ").trim();
    // The existing Chinese index omits final full stops but preserves questions.
    return chinese ? text.replaceFirst("\\.+$", "") : text;
  }

  private static String exact(String text, boolean chinese, Function<String,String> lookup) {
    String key = key(text, chinese);
    if (key.isEmpty()) return "";
    String result = lookup.apply(key);
    String original=text.trim();
    if (result.isEmpty() && !original.isEmpty() &&
        Character.isLetterOrDigit(original.codePointBefore(original.length()))) {
      if (!chinese) result = lookup.apply(key + ".");
      Pattern question = chinese ? CHINESE_QUESTION : RUSSIAN_QUESTION;
      if (result.isEmpty() && question.matcher(key).find()) result = lookup.apply(key + "?");
    }
    return result;
  }

  static String translate(String text, boolean chinese, Function<String,String> lookup) {
    String full = exact(text, chinese, lookup);
    if (!full.isEmpty()) return full;
    // Never present a partial translation of a passage containing an unknown sentence.
    String[] pieces = BOUNDARY.split(text.trim(), 9);
    if (pieces.length < 2 || pieces.length > 8) return "";
    StringBuilder result = new StringBuilder();
    for (String piece : pieces) {
      String match = exact(piece, chinese, lookup);
      if (match.isEmpty()) return "";
      if (result.length() != 0) result.append('\n');
      result.append(match);
    }
    return result.toString();
  }
}
