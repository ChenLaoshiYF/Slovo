package studio.tingye.watch;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.Locale;

public final class WatchActivity extends Activity {
    private static final int PAPER = 0xfffff9ef;
    private static final int BLUE = 0xff045860;
    private static final int MUTED = 0xff304f55;
    private static final int INK = 0xff12343b;
    private static final int EMPHASIS = 0xff045860;

    private Deck deck;
    private boolean revealed;
    private TextView eyebrow, word, meaning;
    private Button primary, retry;
    private LinearLayout controls;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(PAPER);
        getWindow().setNavigationBarColor(PAPER);
        try {
            deck = new Deck(getAssets().open("cards.txt"), getSharedPreferences("review", MODE_PRIVATE),
                    System.currentTimeMillis());
        } catch (IOException error) {
            TextView message = label(14, INK);
            message.setText("词表无法读取");
            setContentView(message);
            return;
        }
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(PAPER);
        // The watch has a static screen. Decode the existing optically frosted photograph once,
        // below 600 KiB of pixels at 270 x 540, and spend no frames on idle animations.
        try(java.io.InputStream stream=getAssets().open("river.webp")){
            android.graphics.BitmapFactory.Options decode=new android.graphics.BitmapFactory.Options();
            decode.inSampleSize=4;
            android.graphics.Bitmap picture=android.graphics.BitmapFactory.decodeStream(stream,null,decode);
            if(picture!=null){
                android.widget.ImageView photo=new android.widget.ImageView(this);
                photo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                photo.setImageBitmap(picture);
                photo.setColorFilter(0xACFFFEF6, android.graphics.PorterDuff.Mode.SRC_ATOP);
                root.addView(photo,new FrameLayout.LayoutParams(-1,-1));
            }
        }catch(IOException unavailable){ /* Keep warm paper on minimal devices. */ }
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            place(page, insets);
            return insets;
        });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) place(page, v.getRootWindowInsets());
        });
        eyebrow = label(12, MUTED);
        word = label(22, INK);
        word.setTypeface(Typeface.SERIF, Typeface.NORMAL);
        word.setTextLocale(new Locale("ru"));
        meaning = label(16, INK);
        page.addView(eyebrow, row(18));
        page.addView(word, row(30));
        page.addView(meaning, row(20));
        controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        page.addView(controls, row(32));
        retry = action("再练", 0xdffffefa, INK);
        primary = action("看释义", BLUE, PAPER);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -1, 1);
        left.rightMargin = dp(4);
        controls.addView(retry, left);
        controls.addView(primary, new LinearLayout.LayoutParams(0, -1, 1));
        retry.setOnClickListener(v -> rate(false));
        primary.setOnClickListener(v -> {
            if (deck.finished()) {
                if (deck.nextDue() <= System.currentTimeMillis()) {
                    deck.startRound(System.currentTimeMillis());
                    show();
                } else finish();
            } else if (revealed) rate(true);
            else reveal();
        });
        word.setOnClickListener(v -> reveal());
        meaning.setOnClickListener(v -> reveal());
        revealed = state != null && !deck.finished() && deck.current().id.equals(state.getString("show"));
        setContentView(root);
        show();
    }

    private void place(LinearLayout page, WindowInsets insets) {
        View parent = (View) page.getParent();
        int width = parent.getWidth();
        int height = parent.getHeight();
        if (width == 0 || height == 0) return;
        boolean round = getResources().getConfiguration().isScreenRound() || (insets != null && insets.isRound());
        int chin = round && insets != null ? insets.getSystemWindowInsetBottom() : 0;
        int side = Math.min(Math.min(width, height - chin), dp(248));
        FrameLayout.LayoutParams bounds = (FrameLayout.LayoutParams) page.getLayoutParams();
        bounds.width = Math.round(side * (round ? .88f : .92f));
        bounds.height = Math.round(side * (round ? .75f : .84f));
        bounds.bottomMargin = chin;
        page.setLayoutParams(bounds);
        // Keep the bottom actions away from the circular screen edge, including older square-reported panels.
        int inset = Math.round(side * .06f);
        if (round) {
            // Button corners must stay four dp inside the circular display even at the lowest row.
            double radius = side * .5 - dp(4);
            double y = bounds.height * .5;
            int halfChord = (int)Math.sqrt(Math.max(0, radius * radius - y * y));
            inset = Math.max(inset, (bounds.width + 1) / 2 - halfChord);
        }
        controls.setPadding(inset, 0, inset, 0);
    }

    private LinearLayout.LayoutParams row(float weight) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView label(int maxSize, int color) {
        TextView label = new TextView(this);
        label.setGravity(Gravity.CENTER);
        label.setIncludeFontPadding(false);
        label.setTextColor(color);
        label.setMaxLines(1);
        label.setAutoSizeTextTypeUniformWithConfiguration(8, maxSize, 1, TypedValue.COMPLEX_UNIT_DIP);
        return label;
    }

    private Button action(String title, int background, int text) {
        Button button = new Button(this);
        button.setText(title);
        button.setTextColor(text);
        button.setPadding(dp(3), 0, dp(3), 0);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(false);
        button.setAllCaps(false);
        button.setMaxLines(1);
        button.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, TypedValue.COMPLEX_UNIT_DIP);
        GradientDrawable fill = new GradientDrawable();
        fill.setCornerRadius(dp(22));
        fill.setStroke(Math.max(1,dp(1)), 0xC6FFFFFF);
        fill.setColor(background);
        button.setStateListAnimator(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x3f86dece), fill, null));
        return button;
    }

    private void reveal() {
        if (revealed || deck.finished()) return;
        revealed = true;
        show();
    }

    private void rate(boolean known) {
        if (!revealed || deck.finished()) return;
        deck.rate(known, System.currentTimeMillis());
        revealed = false;
        show();
    }

    private void show() {
        boolean done = deck.finished();
        word.setClickable(!done && !revealed);
        meaning.setClickable(!done && !revealed);
        retry.setVisibility(revealed && !done ? View.VISIBLE : View.GONE);
        if (done) {
            boolean available = deck.nextDue() <= System.currentTimeMillis();
            int missed = deck.count() - deck.correct();
            eyebrow.setText(deck.count() == 0 ? "本轮已完成" : "本组认识");
            word.setText(deck.count() == 0 ? "Готово" : deck.correct() + " / " + deck.count());
            meaning.setTextColor(MUTED);
            String result = missed == 0 ? "全部认识" : missed + " 词稍后复习";
            meaning.setText(available ? result : nextReview());
            primary.setText(available ? "下一组" : "结束");
            return;
        }
        Deck.Card card = deck.current();
        eyebrow.setText((card.due == 0 ? "新词  " : "复习  ") + (deck.position() + 1) + " / " + deck.count());
        SpannableString accented = new SpannableString(card.word);
        int mark = card.word.indexOf('\u0301');
        int stressed = mark > 0 ? mark - 1 : card.word.indexOf('ё');
        if (stressed >= 0) {
            accented.setSpan(new ForegroundColorSpan(EMPHASIS), stressed, mark > 0 ? mark + 1 : stressed + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        word.setText(accented);
        meaning.setTextColor(revealed ? INK : MUTED);
        meaning.setText(revealed ? card.meaning : card.hint);
        primary.setText(revealed ? "认识" : "看释义");
    }

    private String nextReview() {
        long minutes = Math.max(1, (deck.nextDue() - System.currentTimeMillis() + 59_999L) / 60_000L);
        if (minutes < 60) return minutes + " 分钟后复习";
        if (minutes < 1440) return minutes / 60 + " 小时后复习";
        return minutes / 1440 + " 天后复习";
    }

    @Override protected void onResume() {
        super.onResume();
        if (deck != null && deck.finished()) show();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (revealed && !deck.finished()) state.putString("show", deck.current().id);
        super.onSaveInstanceState(state);
    }
}
