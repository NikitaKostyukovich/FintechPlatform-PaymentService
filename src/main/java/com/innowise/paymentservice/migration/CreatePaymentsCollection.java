package com.innowise.paymentservice.migration;

import io.mongock.api.annotations.BeforeExecution;
import io.mongock.api.annotations.ChangeUnit;
import io.mongock.api.annotations.Execution;
import io.mongock.api.annotations.RollbackBeforeExecution;
import io.mongock.api.annotations.RollbackExecution;
import org.springframework.data.mongodb.core.MongoTemplate;

@ChangeUnit(id = "createPaymentsCollection", order = "001", author = "nikitakostyukovich")
public class CreatePaymentsCollection {

    private static final String COLLECTION = "payments";

    @BeforeExecution
    public void createCollection(MongoTemplate mongoTemplate) {
        if (!mongoTemplate.collectionExists(COLLECTION)) {
            mongoTemplate.createCollection(COLLECTION);
        }
    }

    @RollbackBeforeExecution
    public void rollbackCreateCollection() {
    }

    @Execution
    public void execute() {
    }

    @RollbackExecution
    public void rollback() {
    }
}
