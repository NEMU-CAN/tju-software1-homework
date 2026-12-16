package com.campus.lostfound.catalog.infrastructure;

import com.campus.lostfound.catalog.domain.CatalogDataSource;
import com.campus.lostfound.catalog.domain.CategoryView;
import com.campus.lostfound.catalog.domain.ItemImageSeed;
import com.campus.lostfound.catalog.domain.ItemSeed;
import com.campus.lostfound.catalog.domain.MockDatabase;
import com.campus.lostfound.catalog.domain.UserSeed;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@Component
public class JsonMockCatalogDataSource implements CatalogDataSource {

    private static final Logger log = LoggerFactory.getLogger(JsonMockCatalogDataSource.class);
    private final MockDatabase database;

    public JsonMockCatalogDataSource(
            ObjectMapper objectMapper,
            @Value("${app.mock-data-path:../mock/db.json}") String mockDataPath
    ) {
        Path path = Path.of(mockDataPath).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException("Mock 数据文件不存在：" + path);
        }
        try {
            this.database = objectMapper.readValue(path.toFile(), MockDatabase.class);
            log.info("已载入 Mock 数据：{} 个用户、{} 个分类、{} 条记录", database.users().size(),
                    database.categories().size(), database.items().size());
        } catch (RuntimeException exception) {
            throw new IllegalStateException("无法读取 Mock 数据：" + path, exception);
        }
    }

    @Override
    public List<CategoryView> categories() {
        return database.categories();
    }

    @Override
    public List<ItemSeed> items() {
        return database.items();
    }

    @Override
    public List<ItemImageSeed> images() {
        return database.itemImages();
    }

    @Override
    public Optional<UserSeed> userById(String id) {
        return database.users().stream().filter(user -> user.id().equals(id)).findFirst();
    }

    @Override
    public Optional<UserSeed> userByAccount(String account) {
        return database.users().stream().filter(user -> user.account().equalsIgnoreCase(account)).findFirst();
    }
}
