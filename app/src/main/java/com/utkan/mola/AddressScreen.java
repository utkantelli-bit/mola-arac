package com.utkan.mola;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.Row;
import androidx.car.app.model.SearchTemplate;
import androidx.car.app.model.Template;

/** Araç ekranında adres çubuğu (klavye açılır). */
public class AddressScreen extends Screen {

    private String text = "";

    AddressScreen(@NonNull CarContext ctx) { super(ctx); }

    private void go(String input) {
        String url = Urls.fromInput(input);
        if (url == null) return;
        Hub.open(url);
        getScreenManager().pop();
    }

    private Row row(String title, String target) {
        return new Row.Builder().setTitle(title).setOnClickListener(() -> go(target)).build();
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        ItemList.Builder list = new ItemList.Builder();
        if (!text.trim().isEmpty()) {
            list.addItem(row("Aç / Ara: " + text.trim(), text));
        }
        list.addItem(row("Google", "https://www.google.com"));
        list.addItem(row("YouTube", "https://m.youtube.com"));
        return new SearchTemplate.Builder(new SearchTemplate.SearchCallback() {
                    @Override
                    public void onSearchTextChanged(@NonNull String s) {
                        text = s;
                        invalidate();
                    }

                    @Override
                    public void onSearchSubmitted(@NonNull String s) {
                        go(s);
                    }
                })
                .setHeaderAction(Action.BACK)
                .setSearchHint("Adres yazın veya arayın")
                .setInitialSearchText(text)
                .setShowKeyboardByDefault(true)
                .setItemList(list.build())
                .build();
    }
}
