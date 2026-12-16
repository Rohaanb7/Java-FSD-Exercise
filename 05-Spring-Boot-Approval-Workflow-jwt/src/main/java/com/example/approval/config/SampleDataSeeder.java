package com.example.approval.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.bson.BsonArray;
import org.bson.BsonDocument;
import org.bson.BsonValue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/**
 * Optional startup seeder for cloud deployments (e.g. Render + MongoDB Atlas).
 * Runs only when SEED_SAMPLE_DATA=true and the "users" collection is empty.
 */
@Component
@ConditionalOnProperty(name = "app.seed-sample-data", havingValue = "true")
public class SampleDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleDataSeeder.class);

    private final MongoTemplate mongoTemplate;

    public SampleDataSeeder(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(String... args) throws Exception {
        if (mongoTemplate.getCollection("users").countDocuments() > 0) {
            log.info("SampleDataSeeder: users collection already populated, skipping.");
            return;
        }

        seedCollection("users", Path.of("sample-data/users.json"));
        if (mongoTemplate.getCollection("requests").countDocuments() == 0) {
            seedCollection("requests", Path.of("sample-data/requests.json"));
        }
    }

    private void seedCollection(String collectionName, Path file) throws IOException {
        if (!Files.exists(file)) {
            log.warn("SampleDataSeeder: {} not found, skipping {}", file.toAbsolutePath(), collectionName);
            return;
        }
        String json = Files.readString(file);
        BsonArray array = BsonArray.parse(json);
        List<BsonDocument> docs = array.stream().map(BsonValue::asDocument).toList();
        if (!docs.isEmpty()) {
            mongoTemplate.getDb().getCollection(collectionName, BsonDocument.class).insertMany(docs);
            log.info("SampleDataSeeder: inserted {} documents into '{}'", docs.size(), collectionName);
        }
    }
}
