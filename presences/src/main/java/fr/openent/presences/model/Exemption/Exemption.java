package fr.openent.presences.model.Exemption;

import fr.openent.presences.model.Model;
import io.vertx.core.json.JsonObject;

public abstract class Exemption extends Model {
    protected String start_date;
    protected String end_date;
    protected String structure_id;
    protected String comment;
    protected String subject_id;
    protected Boolean attendance;
    protected Boolean is_every_two_weeks;
    /** L'élève dispensé suit le cours à distance. */
    protected Boolean remote_learning = false;
    /** Document joint { id, name, content_type, size } ; null si aucun. */
    protected JsonObject attachment;

    public abstract String getStartDate();

    public abstract String getEndDate();

    public abstract String getStructureId();

    public abstract String getComment();

    public abstract Boolean isEveryTwoWeeks();

    public abstract Boolean getAttendance();

    public Boolean isRemoteLearning() {
        return remote_learning;
    }

    public JsonObject getAttachment() {
        return attachment;
    }

    public void setAttachment(JsonObject attachment) {
        this.attachment = attachment;
    }
}
