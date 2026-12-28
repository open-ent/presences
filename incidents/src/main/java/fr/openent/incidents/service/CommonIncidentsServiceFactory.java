package fr.openent.incidents.service;

import fr.openent.incidents.service.impl.*;
import fr.openent.presences.common.export.*;
import fr.openent.presences.common.service.*;
import fr.openent.presences.common.service.impl.*;
import io.vertx.core.*;
import io.vertx.core.eventbus.*;
import org.entcore.common.storage.Storage;

public class CommonIncidentsServiceFactory {
    private final Vertx vertx;

    /** Stockage des fichiers joints aux punitions ; null pour les usages sans écriture (ex. export). */
    private final Storage storage;

    public CommonIncidentsServiceFactory(Vertx vertx) {
        this(vertx, null);
    }

    public CommonIncidentsServiceFactory(Vertx vertx, Storage storage) {
        this.vertx = vertx;
        this.storage = storage;
    }

    public IncidentsService incidentsService() {
        return new DefaultIncidentsService(this.vertx.eventBus());
    }

    public PunishmentService punishmentService() {
        return new DefaultPunishmentService(this.vertx.eventBus(), this.storage);
    }

    public GroupService groupService() { return new DefaultGroupService(this.vertx.eventBus()); }

    public EventBus eventBus() {
        return this.vertx.eventBus();
    }

    public Vertx vertx() {
        return this.vertx;
    }

    public ExportData exportData() {
        return new ExportData(this.vertx);
    }
}
