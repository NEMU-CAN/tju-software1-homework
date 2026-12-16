package com.campus.lostfound.catalog.domain;

import java.util.List;

public record MockDatabase(
        List<UserSeed> users,
        List<CategoryView> categories,
        List<ItemSeed> items,
        List<ItemImageSeed> itemImages
) {
    public MockDatabase {
        users = users == null ? List.of() : List.copyOf(users);
        categories = categories == null ? List.of() : List.copyOf(categories);
        items = items == null ? List.of() : List.copyOf(items);
        itemImages = itemImages == null ? List.of() : List.copyOf(itemImages);
    }
}
