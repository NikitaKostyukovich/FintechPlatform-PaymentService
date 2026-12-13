package com.innowise.paymentservice.migration;

import io.mongock.api.annotations.BeforeExecution;
import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackBeforeExecution;
import io.mongock.api.annotations.RollbackExecution;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.IndexOperations;

import java.util.List;

@ChangeUnit(id = "createPaymentsIndexes", order = "002", author = "nikitakostyukovich")
public class CreatePaymentsIndexes {

    private static final List<String> FIELDS = List.of("user_id", "order_id", "status");

    @BeforeExecution
    public void createIndexes(MongoTemplate mongoTemplate) {
        IndexOperations indexes = mongoTemplate.indexOps("payments");
        for (String field : FIELDS) {
            indexes.createIndex(new Index().on(field, Direction.ASC).named(indexName(field)));
        }
    }

    @RollbackBeforeExecution
    public void rollbackCreateIndexes(MongoTemplate mongoTemplate) {
        IndexOperations indexes = mongoTemplate.indexOps("payments");
        List<String> existingNames = indexes.getIndexInfo().stream()
                .map(IndexInfo::getName)
                .toList();

        for (String field : FIELDS) {
            String name = indexName(field);
            if (existingNames.contains(name)) {
                indexes.dropIndex(name);
            }
        }
    }

    private String indexName(String field) {
        return "idx_payments_" + field;
    }

    @Execution
    public void execute() {
    }

    @RollbackExecution
    public void rollback() {


    }
}
