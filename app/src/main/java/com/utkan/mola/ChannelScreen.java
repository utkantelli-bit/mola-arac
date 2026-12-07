package com.utkan.mola;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;

/** Araç ekranında kanal listesi. */
public class ChannelScreen extends Screen {

    ChannelScreen(@NonNull CarContext ctx) { super(ctx); }

    @NonNull
    @Override
    public Template onGetTemplate() {
        ItemList.Builder list = new ItemList.Builder();
        for (ChannelStore.Channel ch : ChannelStore.list(getCarContext())) {
            final String url = ch.url;
            list.addItem(new Row.Builder()
                    .setTitle(ch.name)
                    .setOnClickListener(() -> {
                        Hub.open(url);
                        getScreenManager().pop();
                    })
                    .build());
        }
        return new ListTemplate.Builder()
                .setTitle("Kanallar")
                .setHeaderAction(Action.BACK)
                .setSingleList(list.build())
                .build();
    }
}
