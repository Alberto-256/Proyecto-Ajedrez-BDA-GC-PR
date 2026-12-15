/* Nota: Se contó con ayuda de Claude para realizar los javadocs y mejorar la seguridad de los métodos. */
package com.albertoypaola.dao;

import com.albertoypaola.db.MongoConnection;
import com.albertoypaola.models.Jugador;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;

/**
 * Acceso a datos de la colección {@code jugadores} de MongoDB.
 *
 * Convierte entre el modelo {@link Jugador} y el documento almacenado, que tiene la siguiente forma:
 * {
 *    _id:            ObjectId,
 *    username:       String (único),
 *    password_hash:  String (hash de la contraseña, no debe ser texto plano),
 *    elo_actual:     Integer,
 *    fecha_registro: String (en formato ISO-8601, por ejemplo, "2026-12-12")
 * }
 * 
 * Tomar en cuenta que el {@code username} es único.
 *
 * @author Paola
 */
public class JugadorDAO {
  /** Nombre de la colección. */
  private static final String C_JUGADORES = "jugadores";
  /** Campo del identificador del documento. */
  private static final String F_ID = "_id";
  /** Campo del nombre de usuario. */
  private static final String F_USERNAME = "username";
  /** Campo del hash de la contraseña. */
  private static final String F_PASSWORD_HASH = "password_hash";
  /** Campo del Elo actual. */
  private static final String F_ELO = "elo_actual";
  /** Campo de la fecha de registro. */
  private static final String F_FECHA = "fecha_registro";
  /** Elo que se asume si un documento no trae el campo {@code elo_actual}. */
  private static final int ELO_POR_DEFECTO = 400;
  /** Máximo de jugadores que puede devolver {@link #obtenerRankingPorElo(int)}. */
  private static final int MAX_RANKING = 100;
  
  /** Colección de jugadores. */
  private final MongoCollection<Document> collection;

  /**
   * Crea el DAO usando la conexión compartida de {@link MongoConnection} y se asegura de que existan
   * los índices necesarios: único sobre {@code username} y compuesto (Elo descendente, {@code username}
   * ascendente) para el ranking.
   *
   * @throws IllegalStateException si no se puede obtener la conexión a la base de datos.
   * @throws com.mongodb.MongoException si falla la creación de los índices.
   */
  public JugadorDAO() {
    this.collection = MongoConnection.getDatabase().getCollection(C_JUGADORES);
    crearIndices();
  }

  /**
   * Cuenta cuántos jugadores hay registrados. Es el dato de "jugadores registrados" del dashboard.
   * 
   * @return La cantidad de jugadores; 0 si no hay ninguno.
   * @throws com.mongodb.MongoException si falla la comunicación con la base de datos.
   */
  public long contarJugadores() {
    long total = this.collection.countDocuments();
    return total;
  }

  /**
   * Crea los índices de la colección si aún no existen.
   */
  private void crearIndices() {
    this.collection.createIndex(Indexes.ascending(F_USERNAME), new IndexOptions().unique(true));
    this.collection.createIndex(Indexes.compoundIndex(Indexes.descending(F_ELO), Indexes.ascending(F_USERNAME)));
  }

  /*    Conversión    */
  
  /**
   * Convierte un {@link Jugador} en el documento que se guarda en MongoDB. El {@code _id} solo se incluye si el
   * jugador ya tiene id.
   *
   * @param jugador Jugador a convertir.
   * @return El documento equivalente.
   * @throws IllegalArgumentException si el id del jugador no es un ObjectId válido.
   */
  private static Document toDocument(Jugador jugador) {
    Document doc = new Document(F_USERNAME, jugador.getUsername())
                        .append(F_PASSWORD_HASH, jugador.getPasswordHash())
                        .append(F_ELO, jugador.getEloActual())
                        .append(F_FECHA, jugador.getFechaRegistro().toString());

    if (jugador.getId() != null) {
      doc.append(F_ID, new ObjectId(jugador.getId()));
    }
    return doc;
  }

  /**
   * Convierte un documento de MongoDB en un {@link Jugador} usando el constructor de jugador
   * existente (el que recibe id y fecha de registro).
   * 
   * @param doc Documento leído de la colección: puede ser {@code null}.
   * @return El jugador, o {@code null} si {@code doc} es {@code null}.
   */
  private static Jugador toJugador(Document doc) {
    if (doc == null) {
      return null;
    }

    String id = doc.getObjectId(F_ID).toHexString();
    String username = doc.getString(F_USERNAME);
    String passwordHash = doc.getString(F_PASSWORD_HASH);
    int elo = doc.getInteger(F_ELO, ELO_POR_DEFECTO);
    LocalDate fechaRegistro = LocalDate.parse(doc.getString(F_FECHA));

    return new Jugador(id, username, passwordHash, elo, fechaRegistro);
  }

  /**
   * Indica si una excepción de escritura corresponde a una clave duplicada (por ejemplo, un {@code username}
   * que ya existe).
   *
   * @param mwe Excepción de escritura de MongoDB.
   * @return {@code true} si el error es por clave duplicada.
   */
  private static boolean esDuplicado(MongoWriteException mwe) {
    return mwe.getError().getCategory() == ErrorCategory.DUPLICATE_KEY;
  }

  /**
   * Valida que un texto no sea nulo ni esté vacío.
   *
   * @param valor Texto a validar.
   * @param nombre Nombre del parámetro, para el mensaje de error.
   * @throws NullPointerException si {@code valor} es nulo.
   * @throws IllegalArgumentException si {@code valor} está vacío.
   */
   private static void validarTexto(String valor, String nombre) {
    Objects.requireNonNull(valor, nombre + " no puede ser nulo.");
    if (valor.isBlank()) {
      throw new IllegalArgumentException(nombre + " no puede estar vacío.");
    }
   }

  /*    CRUD    */

  /*    Create    */

  /**
   * Registra un jugador nuevo. Si se guarda, el {@code id} generado por MongoDB se asigna al
   * objeto recibido.
   *
   * @param jugador Jugador a registrar.
   * @return {@code true} si se registró; {@code false} si ya existe un jugador con ese {@code username}.
   * @throws NullPointerException si {@code jugador} es nulo.
   * @throws IllegalArgumentException si el id del jugador (si lo tiene) no es un ObjectId válido.
   */
  public boolean registrarJugador(Jugador jugador) {
    Objects.requireNonNull(jugador, "jugador no puede ser nulo.");

    Document doc = toDocument(jugador);
    try {
      this.collection.insertOne(doc);
    } catch (MongoWriteException mwe) {
      if (esDuplicado(mwe)) {
        return false;
      }
      throw mwe;
    }

    jugador.setId(doc.getObjectId(F_ID).toHexString());
    return true;
  }

  /*    Read    */

  /**
   * Busca un jugador por su nombre de usuario.
   *
   * @param username Nombre de usuario a buscar.
   * @return El jugador, o {@code null} si no existe.
   * @throws NullPointerException si {@code username} es nulo.
   */
  public Jugador buscarPorUsername(String username) {
    Objects.requireNonNull(username, "username no puede ser nulo.");

    Bson filter = Filters.eq(F_USERNAME, username);
    Document doc = this.collection.find(filter).first();
    return toJugador(doc);
  }

  /**
   * Obtiene los jugadores con mayor Elo, de mayor a menor. Si dos jugadores tienen el mismo Elo,
   * se ordenan alfabéticamente por {@code username} para que el orden sea siempre el mismo.
   *
   * @param limite Cantidad máxima de jugadores a devolver (de 1 a {@value #MAX_RANKING}).
   * @return Lista con a lo más {@code limite} jugadores; vacía si no hay jugadores.
   * @throws IllegalArgumentException si {@code limite} está fuera del rango permitido.
   */
  public List<Jugador> obtenerRankingPorElo(int limite) {
    if (limite < 1 || limite > MAX_RANKING) {
      throw new IllegalArgumentException("limite debe estar entre 1 y " + MAX_RANKING + ".");
    }

    Bson sort = Sorts.orderBy(Sorts.descending(F_ELO), Sorts.ascending(F_USERNAME));
    List<Document> docs = this.collection.find().sort(sort).limit(limite).into(new ArrayList<>());

    List<Jugador> ranking = new ArrayList<>(docs.size());
    for (Document doc : docs) {
      ranking.add(toJugador(doc));
    }
    return ranking;
  }

  /*    Update    */

  /**
   * Cambia el nombre de usuario de un jugador. Si se cambia, también se actualiza el objeto recibido
   * para que siga coincidiendo con la base de datos.
   *
   * @param jugador Jugador cuyo nombre se cambiará (se identifica por su {@code username} actual).
   * @param newUsername Nuevo nombre de usuario.
   * @return {@code true} si se cambió; {@code false} si el jugador no existe o el nuevo nombre ya lo
   *         usa otro jugador.
   * @throws NullPointerException si {@code jugador} o {@code newUsername} son nulos.
   * @throws IllegalArgumentException si {@code newUsername} está vacío o es un nombre reservado.
   */
  public boolean actualizarUsername(Jugador jugador, String newUsername) {
    Objects.requireNonNull(jugador, "jugador no puede ser nulo.");
    validarTexto(newUsername, "newUsername");

    if (Jugador.esUsernameReservado(newUsername)) {
      throw new IllegalArgumentException("newUsername es un nombre reservado.");
    }
    
    Bson filter = Filters.eq(F_USERNAME, jugador.getUsername());
    Bson update = Updates.set(F_USERNAME, newUsername);
    try {
      UpdateResult result = this.collection.updateOne(filter, update);
      if (result.getMatchedCount() == 0) {
        return false;
      }
    } catch (MongoWriteException mwe) {
      if (esDuplicado(mwe)) {
        return false;
      }
      throw mwe;
    }

    jugador.setUsername(newUsername);
    return true;
  }

  /**
   * Cambia el hash de la contraseña de un jugador. Si se cambia, también se actualiza el objeto
   * recibido.
   *
   * @param jugador Jugador cuya contraseña se cambiará (se identifica por su {@code username}).
   * @param newPasswordHash Nuevo hash de la contraseña. Debe llegar ya calculado: nunca la contraseña
   *                        en texto plano.
   * @return {@code true} si se cambió; {@code false} si el jugador no existe.
   * @throws NullPointerException si {@code jugador} o {@code newPasswordHash} son nulos.
   * @throws IllegalArgumentException si {@code newPasswordHash} está vacío.
   */
  public boolean actualizarPassword(Jugador jugador, String newPasswordHash) {
    Objects.requireNonNull(jugador, "jugador no puede ser nulo.");
    validarTexto(newPasswordHash, "newPasswordHash");
    
    Bson filter = Filters.eq(F_USERNAME, jugador.getUsername());
    Bson update = Updates.set(F_PASSWORD_HASH, newPasswordHash);
    UpdateResult result = this.collection.updateOne(filter, update);
    if (result.getMatchedCount() == 0) {
      return false;
    }

    jugador.setPasswordHash(newPasswordHash);
    return true;
  }

  /**
   * Fija el Elo de un jugador en un valor exacto.
   *
   * @param username Nombre de usuario del jugador.
   * @param newElo Nuevo Elo (no negativo).
   * @return {@code true} si se actualizó; {@code false} si el jugador no existe.
   * @throws NullPointerException si {@code username} es nulo.
   * @throws IllegalArgumentException si {@code newElo} es negativo.
   */
  public boolean actualizarElo(String username, int newElo) {
    Objects.requireNonNull(username, "username no puede ser nulo.");
    if (newElo < 0) {
      throw new IllegalArgumentException("newElo no puede ser negativo.");
    }
    
    Bson filter = Filters.eq(F_USERNAME, username);
    Bson update = Updates.set(F_ELO, newElo);
    UpdateResult result = this.collection.updateOne(filter, update);
    return result.getMatchedCount() > 0;
  }

  /**
   * Suma (o resta, si es negativo) puntos al Elo de un jugador de forma atómica. El Elo no baja de 0.
   *
   * @param username Nombre de usuario del jugador.
   * @param delta Cambio a aplicar (positivo o negativo).
   * @return {@code true} si se actualizó; {@code false} si el jugador no existe.
   * @throws NullPointerException si {@code username} es nulo.
   */
  public boolean ajustarElo(String username, int delta) {
    Objects.requireNonNull(username, "username no puede ser nulo.");

    Bson filter = Filters.eq(F_USERNAME, username);
    List<Bson> update = pipelineAjusteElo(delta);
    UpdateResult result = this.collection.updateOne(filter, update);
    return result.getMatchedCount() > 0;
  }

  /**
   * Igual que {@link #ajustarElo(String, int)}, pero ejecutado dentro de la transacción de la sesión
   * recibida: el cambio solo queda definitivo si la transacción se confirma. Lo utiliza
   * {@link PartidaDAO#registrarPartidaYActualizarElo(com.albertoypaola.models.Partida, int, int)}.
   *
   * @param session Sesión con la transacción en curso (ver {@link MongoConnection#startSession()}).
   * @param username Nombre de usuario del jugador.
   * @param delta Cambio a aplicar (positivo o negativo).
   * @return {@code true} si se actualizó; {@code false} si el jugador no existe.
   * @throws NullPointerException si {@code session} o {@code username} son nulos.
   */
  public boolean ajustarElo(ClientSession session, String username, int delta) {
    Objects.requireNonNull(session, "session no puede ser nula.");
    Objects.requireNonNull(username, "username no puede ser nulo.");

    Bson filter = Filters.eq(F_USERNAME, username);
    List<Bson> update = pipelineAjusteElo(delta);
    UpdateResult result = this.collection.updateOne(session, filter, update);
    return result.getMatchedCount() > 0;
  }

  /**
   * Construye la actualización con pipeline que suma {@code delta} al Elo sin bajar de 0. Se comparte
   * entre las dos versiones de {@code ajustarElo} para que la regla viva en un solo lugar.
   *
   * @param delta Cambio a aplicar (positivo o negativo).
   * @return El pipeline de actualización.
   */
  private static List<Bson> pipelineAjusteElo(int delta) {
    Document suma = new Document("$add", Arrays.asList("$" + F_ELO, delta));
    Document nuevoElo = new Document("$max", Arrays.asList(0, suma));
    return Arrays.asList(new Document("$set", new Document(F_ELO, nuevoElo)));
  }

  /*    Delete    */

  /**
   * Elimina a un jugador por su nombre de usuario.
   *
   * @param username Nombre de usuario del jugador a eliminar.
   * @return {@code true} si se eliminó; {@code false} si no existía.
   * @throws NullPointerException si {@code username} es nulo.
   */
  public boolean eliminarJugador(String username) {
    Objects.requireNonNull(username, "username no puede ser nulo.");
    
    Bson filter = Filters.eq(F_USERNAME, username);
    DeleteResult result = this.collection.deleteOne(filter);
    return result.getDeletedCount() > 0;
  }
}
