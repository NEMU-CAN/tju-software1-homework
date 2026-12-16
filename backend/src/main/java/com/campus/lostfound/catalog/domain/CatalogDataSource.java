package com.campus.lostfound.catalog.domain;

import java.util.List;
import java.util.Optional;

/**
 * 目录数据端口。后续数据库成员可用 JPA/MyBatis 实现替换 Mock 实现，应用层无需改接口。
 */
public interface CatalogDataSource {
    List<CategoryView> categories();

    List<ItemSeed> items();

    List<ItemImageSeed> images();

    Optional<UserSeed> userById(String id);

    Optional<UserSeed> userByAccount(String account);
}
