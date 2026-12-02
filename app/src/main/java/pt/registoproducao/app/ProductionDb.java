package pt.registoproducao.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * Base de dados de produção. O nome do ficheiro (producao.db), a versão (4) e o esquema
 * são iguais aos da v4.x, para que a atualização mantenha todos os registos.
 *
 * turnos:      id, data (yyyy-MM-dd), turno, inicio, fim, observacoes
 * referencias: id, turno_id, referencia (n.º da obra), boas, defeituosas, observacoes,
 *              estado (0 = em curso, 1 = concluída), cliente
 */
public class ProductionDb extends SQLiteOpenHelper {

    static final String NAME = "producao.db";
    static final int VERSION = 4;

    private static final String CREATE_TURNOS = "CREATE TABLE turnos (id INTEGER PRIMARY KEY AUTOINCREMENT,"
            + "data TEXT NOT NULL,turno TEXT NOT NULL,inicio TEXT NOT NULL,fim TEXT NOT NULL,observacoes TEXT NOT NULL)";
    private static final String CREATE_REFS = "CREATE TABLE referencias (id INTEGER PRIMARY KEY AUTOINCREMENT,"
            + "turno_id INTEGER NOT NULL REFERENCES turnos(id) ON DELETE CASCADE,referencia TEXT NOT NULL,"
            + "boas INTEGER NOT NULL DEFAULT 0,defeituosas INTEGER NOT NULL DEFAULT 0,observacoes TEXT NOT NULL DEFAULT '',"
            + "estado INTEGER NOT NULL DEFAULT 1,cliente TEXT NOT NULL DEFAULT '')";

    public ProductionDb(Context c) {
        super(c, NAME, null, VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_TURNOS);
        db.execSQL(CREATE_REFS);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        // Migração idêntica à da v4.x (registos -> turnos + referencias, depois colunas novas).
        if (oldV < 2) {
            db.execSQL(CREATE_TURNOS);
            db.execSQL("CREATE TABLE referencias (id INTEGER PRIMARY KEY AUTOINCREMENT,turno_id INTEGER NOT NULL "
                    + "REFERENCES turnos(id) ON DELETE CASCADE,referencia TEXT NOT NULL,boas INTEGER NOT NULL,"
                    + "defeituosas INTEGER NOT NULL,observacoes TEXT NOT NULL)");
            db.execSQL("INSERT INTO turnos SELECT id,data,turno,inicio,fim,observacoes FROM registos");
            db.execSQL("INSERT INTO referencias(turno_id,referencia,boas,defeituosas,observacoes) SELECT id,"
                    + "'Sem referência (registo antigo)',boas,defeituosas,'' FROM registos");
            db.execSQL("DROP TABLE registos");
        }
        if (oldV < 3 && !hasColumn(db, "referencias", "estado")) {
            db.execSQL("ALTER TABLE referencias ADD COLUMN estado INTEGER NOT NULL DEFAULT 1");
        }
        if (oldV < 4 && !hasColumn(db, "referencias", "cliente")) {
            db.execSQL("ALTER TABLE referencias ADD COLUMN cliente TEXT NOT NULL DEFAULT ''");
        }
    }

    private static boolean hasColumn(SQLiteDatabase db, String table, String col) {
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            while (c.moveToNext()) if (col.equals(c.getString(1))) return true;
        }
        return false;
    }

    // ---------- Turnos ----------

    public long createShift(String date, String shift, String start, String end) {
        ContentValues v = new ContentValues();
        v.put("data", date);
        v.put("turno", shift);
        v.put("inicio", start);
        v.put("fim", end);
        v.put("observacoes", "");
        return getWritableDatabase().insertOrThrow("turnos", null, v);
    }

    public void deleteShift(long id) {
        getWritableDatabase().delete("turnos", "id=?", new String[]{String.valueOf(id)});
    }

    public Cursor shift(long id) {
        return getReadableDatabase().rawQuery("SELECT * FROM turnos WHERE id=?", new String[]{String.valueOf(id)});
    }

    /** Todos os turnos com totais das obras concluídas e contagem de obras em curso. */
    public Cursor shifts() {
        return getReadableDatabase().rawQuery("SELECT t.*,"
                + "COALESCE(SUM(CASE WHEN r.estado=1 THEN r.boas ELSE 0 END),0) boas,"
                + "COALESCE(SUM(CASE WHEN r.estado=1 THEN r.defeituosas ELSE 0 END),0) defeituosas,"
                + "COUNT(r.id) quantidade_referencias,"
                + "COALESCE(SUM(CASE WHEN r.estado=0 THEN 1 ELSE 0 END),0) abertas,"
                + "COALESCE(SUM(CASE WHEN r.estado=1 THEN 1 ELSE 0 END),0) concluidas "
                + "FROM turnos t LEFT JOIN referencias r ON r.turno_id=t.id GROUP BY t.id ORDER BY t.data DESC,t.id DESC", null);
    }

    /** Turnos que ainda têm obras em curso (mais recente primeiro). */
    public Cursor openShifts() {
        return getReadableDatabase().rawQuery("SELECT t.*,COUNT(r.id) abertas FROM turnos t "
                + "JOIN referencias r ON r.turno_id=t.id AND r.estado=0 GROUP BY t.id ORDER BY t.data DESC,t.id DESC", null);
    }

    // ---------- Obras ----------

    public long addWork(long shiftId, String ref, String client) {
        ContentValues v = new ContentValues();
        v.put("turno_id", shiftId);
        v.put("referencia", ref);
        v.put("cliente", client);
        v.put("boas", 0);
        v.put("defeituosas", 0);
        v.put("observacoes", "");
        v.put("estado", 0);
        return getWritableDatabase().insertOrThrow("referencias", null, v);
    }

    public void finish(long id, int good, int bad, String notes) {
        ContentValues v = new ContentValues();
        v.put("boas", good);
        v.put("defeituosas", bad);
        v.put("observacoes", notes);
        v.put("estado", 1);
        getWritableDatabase().update("referencias", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void updateWork(long id, String ref, String client, int good, int bad, String notes) {
        ContentValues v = new ContentValues();
        v.put("referencia", ref);
        v.put("cliente", client);
        v.put("boas", good);
        v.put("defeituosas", bad);
        v.put("observacoes", notes);
        getWritableDatabase().update("referencias", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void reopenWork(long id) {
        ContentValues v = new ContentValues();
        v.put("estado", 0);
        getWritableDatabase().update("referencias", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteWork(long id) {
        getWritableDatabase().delete("referencias", "id=?", new String[]{String.valueOf(id)});
    }

    public Cursor works(long shiftId) {
        return getReadableDatabase().rawQuery("SELECT * FROM referencias WHERE turno_id=? ORDER BY estado ASC,id DESC",
                new String[]{String.valueOf(shiftId)});
    }

    public Cursor work(long id) {
        return getReadableDatabase().rawQuery("SELECT * FROM referencias WHERE id=?", new String[]{String.valueOf(id)});
    }

    /** Obras concluídas com dados do turno, filtradas por texto (obra, cliente ou observações). */
    public Cursor completed(String filter) {
        String f = "%" + (filter == null ? "" : filter.trim()) + "%";
        return getReadableDatabase().rawQuery("SELECT r.*,t.data,t.turno FROM referencias r JOIN turnos t ON t.id=r.turno_id "
                + "WHERE r.estado=1 AND (r.referencia LIKE ? OR r.cliente LIKE ? OR r.observacoes LIKE ?) "
                + "ORDER BY t.data DESC,r.id DESC", new String[]{f, f, f});
    }

    /** Totais de obras concluídas entre duas datas (inclusive), agrupados por dia. */
    public Cursor dailyTotals(String from, String to) {
        return getReadableDatabase().rawQuery("SELECT t.data,SUM(r.boas) boas,SUM(r.defeituosas) defeituosas,COUNT(r.id) obras "
                + "FROM referencias r JOIN turnos t ON t.id=r.turno_id WHERE r.estado=1 AND t.data BETWEEN ? AND ? "
                + "GROUP BY t.data", new String[]{from, to});
    }

    /** Todas as obras (para exportação CSV). */
    public Cursor exportRows() {
        return getReadableDatabase().rawQuery("SELECT t.data,t.turno,t.inicio,t.fim,r.referencia,r.cliente,r.boas,"
                + "r.defeituosas,r.observacoes,r.estado FROM turnos t LEFT JOIN referencias r ON r.turno_id=t.id "
                + "ORDER BY t.data DESC,t.id DESC,r.id DESC", null);
    }
}
