package com.reviewremote.helper;

import android.os.Bundle;
import android.view.View;

import com.reviewremote.helper.wording.Languages;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** How the text of a card is put in words. */
public class WordingActivity extends Page {
    private Row home, articles;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        frame("Wording", true);
    }

    @Override
    void build() {
        group("Languages");
        home = row("My language", null).tap(new Runnable() {
            @Override
            public void run() {
                pickHome();
            }
        });
        note("My language is the one your decks explain things in. The language a deck teaches comes from its name, such as "
                + "\"Swedish\".");
        articles = toggle("Add \"the\" and \"to\"", "\"window\" is read \"the window\" if the answer is \"la ventana\", and "
                + "\"walk\" is read \"to walk\" if it's \"caminar (v)\".", Settings.addsArticles(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                SpokenCards.setAddsArticles(WordingActivity.this, on);
            }
        });
        group("Signs and short forms");
        link("My rules", "What the signs on your own cards mean", RulesActivity.class, RulesActivity.RULES);
        note("Word kinds and spelling notes, such as (noun) or (no D), need no rule: they are read after the question. "
                + "A meaning in bold or underlined among others that aren't is always stressed.");
        showHome();
    }

    private void showHome() {
        String code = Settings.homeLanguage(this);
        home.below(new Locale(code).getDisplayLanguage(Locale.ENGLISH));
        articles.setVisibility(code.equals("en") ? View.VISIBLE : View.GONE);  // the words are English
        ((Group) articles.getParent()).shape();
    }

    private void pickHome() {
        final List<String> codes = new ArrayList<>(Languages.HOMES);
        Collections.sort(codes, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return new Locale(a).getDisplayLanguage(Locale.ENGLISH).compareTo(new Locale(b).getDisplayLanguage(Locale.ENGLISH));
            }
        });
        String[] items = new String[codes.size()];
        for (int i = 0; i < items.length; i++) {
            Locale l = new Locale(codes.get(i));
            items[i] = l.getDisplayLanguage(Locale.ENGLISH) + (codes.get(i).equals("en") ? "" : " (" + l.getDisplayLanguage(l) + ")");
        }
        pick("My language", items, codes.indexOf(Settings.homeLanguage(this)), new Picked() {
            @Override
            public void picked(int which) {
                SpokenCards.setHomeLanguage(WordingActivity.this, codes.get(which));
                showHome();
            }
        });
    }
}
