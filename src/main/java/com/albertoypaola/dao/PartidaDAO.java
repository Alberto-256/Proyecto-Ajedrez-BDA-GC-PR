/* Nota: Se contó con ayuda de Claude para realizar los javadocs y mejorar la seguridad de los métodos. */
package com.albertoypaola.dao;

import com.albertoypaola.db.MongoConnection;
import com.albertoypaola.models.EstadisticasJugador;
import com.albertoypaola.models.Jugador;
import com.albertoypaola.models.JugadorPartida;
import com.albertoypaola.models.Partida;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import com.mongodb.TransactionOptions;
import com.mongodb.WriteConcern;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.mongodb.client.result.UpdateResult;

/**
 * Acceso a datos de la colección {@code partidas} de MongoDB.
 *
 * Convierte entre el modelo {@link Partida} y el documento almacenado que tiene la siguiente forma:
 * {
 *    _id:               ObjectId,
 *    blancas:           { username: String, elo: Integer },
 *    negras:            { username: String, elo: Integer },
 *    resultado:         String (formato "#-#", por ejemplo "1-0"),
 *    apertura:          String,
 *    total_movimientos: Integer,
 *    fecha_fin:         String (ISO-8601, por ejemplo "2026-12-13")
 * }
 *
 * @author Paola
 */
public class PartidaDAO {
  /**
   * Nombre que sustituye al jugador eliminado que jugó con blancas. Empieza con el prefijo
   * reservado {@link Jugador#PREFIJO_RESERVADO}.
   */
  public static final String ELIMINADO_BLANCAS = Jugador.PREFIJO_RESERVADO + "-blancas]";
  /**
   * Nombre que sustituye al jugador eliminado que jugó con negras. Empieza con el prefijo
   * reservado {@link Jugador#PREFIJO_RESERVADO}.
   */
  public static final String ELIMINADO_NEGRAS = Jugador.PREFIJO_RESERVADO + "-negras]";
  
  /** Nombre de la colección. */
  private static final String C_PARTIDAS = "partidas";
  /** Campo del identificador del documento. */
  private static final String F_ID = "_id";
  /** Campo del jugador con piezas blancas (subdocumento). */
  private static final String F_BLANCAS = "blancas";
  /** Campo del jugador con piezas negras (subdocumento). */
  private static final String F_NEGRAS = "negras";
  /** Campo del resultado de la partida, en formato {@code #-#}. */
  private static final String F_RESULTADO = "resultado";
  /** Campo del nombre de la apertura jugada. */
  private static final String F_APERTURA = "apertura";
  /** Campo de la cantidad total de movimientos de la partida. */
  private static final String F_TOTAL_MOVIMIENTOS = "total_movimientos";
  /** Campo de la fecha en que finalizó la partida. */
  private static final String F_FECHA = "fecha_fin";
  /** Campo del nombre de usuario dentro de un subdocumento de jugador. */
  private static final String F_USERNAME = "username";
  /** Campo del Elo dentro de un subdocumento de jugador. */
  private static final String F_ELO = "elo";

  /** Ruta del nombre de usuario del jugador con blancas. */
  private static final String P_BLANCAS_USERNAME = F_BLANCAS + "." + F_USERNAME;
  /** Ruta del nombre de usuario del jugador con negras. */
  private static final String P_NEGRAS_USERNAME = F_NEGRAS + "." + F_USERNAME;
  /** Nombre del campo con el conteo en la agregación de aperturas. */
  private static final String F_TOTAL = "total";
  /** Máximo de resultados que puede pedir una lectura de varias partidas. */
  private static final int MAX_RESULTADOS = 100;
  /** Máximo de días que puede abarcar el rango de {@link #contarPartidasPorDia(LocalDate, LocalDate)}. */
  private static final int MAX_DIAS_RANGO = 366;
  /** Nombre del campo con las victorias en la agregación de estadísticas. */
  private static final String F_VICTORIAS = "victorias";
  /** Nombre del campo con las derrotas en la agregación de estadísticas. */
  private static final String F_DERROTAS = "derrotas";
  /** Nombre del campo con las tablas en la agregación de estadísticas. */
  private static final String F_TABLAS = "tablas";

  /** Colección de partidas. */
  private final MongoCollection<Document> collection;

  /** DAO de jugadores, usado para ajustar el Elo dentro de la transacción de fin de partida. */
  private final JugadorDAO jugadorDAO;

  /**
   * Crea el DAO usando la conexión compartida de {@link MongoConnection} y se asegura de que
   * existen los índices necesarios: uno por el nombre de cada jugador (blancas y negras, para
   * buscar las partidas de un jugador) y uno por fecha de fin.
   *
   * Conviene crear una sola instancia y reutilizarla.
   *
   * @throws IllegalStateException si no se puede obtener la conexión a la base de datos.
   * @throws com.mongodb.MongoException si falla la creación de los índices.
   */
  public PartidaDAO() {
    this(new JugadorDAO());
  }

  /**
   * Crea el DAO con un {@link JugadorDAO} ya existente, que se usa para ajustar el Elo de los
   * jugadores dentro de la transacción de
   * {@link #registrarPartidaYActualizarElo(Partida, int, int)}.
   *
   * @param jugadorDAO DAO de jugadores que se reutilizará.
   * @throws NullPointerException si {@code jugadorDAO} es nulo.
   * @throws IllegalStateException si no se puede obtener la conexión a la base de datos.
   * @throws com.mongodb.MongoException si falla la creación de los índices.
   */
  public PartidaDAO(JugadorDAO jugadorDAO) {
    this.jugadorDAO = Objects.requireNonNull(jugadorDAO, "jugadorDAO no puede ser nulo.");
    this.collection = MongoConnection.getDatabase().getCollection(C_PARTIDAS);
    crearIndices();
  }

  /**
   * Crea los índices de la colección si aún no existen. Ninguno es único: un mismo jugador
   * aparece en muchas partidas.
   */
  private void crearIndices() {
    this.collection.createIndex(Indexes.ascending(P_BLANCAS_USERNAME));
    this.collection.createIndex(Indexes.ascending(P_NEGRAS_USERNAME));
    this.collection.createIndex(Indexes.descending(F_FECHA));
  }

  /*    Conversión    */

  /**
   * Convierte un {@link JugadorPartida} en el subdocumento que se guarda dentro de la partida.
   *
   * @param jugador Participante a convertir.
   * @return El subdocumento con {@code username} y {@code elo}.
   */
  private static Document toDocument(JugadorPartida jugador) {
    return new Document(F_USERNAME, jugador.getUsername())
                .append(F_ELO, jugador.getElo());
  }

  /**
   * Convierte un {@link Partida} en el documento que se guarda en MongoDB. El {@code _id} solo se
   * incluye si la partida ya tiene id.
   *
   * @param partida Partida a convertir.
   * @return El documento equivalente.
   * @throws IllegalArgumentException si el id de la partida no es un ObjectId válido.
   */
  private static Document toDocument(Partida partida) {
    Document doc = new Document(F_BLANCAS, toDocument(partida.getBlancas()))
                        .append(F_NEGRAS, toDocument(partida.getNegras()))
                        .append(F_RESULTADO, partida.getResultado())
                        .append(F_APERTURA, partida.getApertura())
                        .append(F_TOTAL_MOVIMIENTOS, partida.getTotalMovimientos())
                        .append(F_FECHA, partida.getFechaFin().toString());

    if (partida.getId() != null) {
      doc.append(F_ID, new ObjectId(partida.getId()));
    }
    return doc;
  }

  /**
   * Convierte un subdocumento de jugador en un {@link JugadorPartida}.
   *
   * @param doc Subdocumento leído de la partida; puede ser {@code null} si está dañado.
   * @param campo Nombre del campo del que viene ({@code blancas} o {@code negras}), para el
   *              mensaje de error.
   * @return El participante.
   * @throws IllegalStateException si el subdocumento o alguno de sus campos no existe.
   */
  private static JugadorPartida toJugadorPartida(Document doc, String campo) {
    requerido(doc, campo);
    String username = requerido(doc.getString(F_USERNAME), campo + "." + F_USERNAME);
    int elo = requerido(doc.getInteger(F_ELO), campo + "." + F_ELO);
    return new JugadorPartida(username, elo);
  }

  /**
   * Convierte un documento de MongoDB en una {@link Partida} usando el constructor de partida
   * existente (el que recibe id y fecha de fin).
   *
   * @param doc Documento leído de la colección; puede ser {@code null}.
   * @return La partida, o {@code null} si {@code doc} es {@code null}.
   * @throws IllegalStateException si al documento le falta algún campo obligatorio.
   */
  private static Partida toPartida(Document doc) {
    if (doc == null) {
      return null;
    }

    String id = requerido(doc.getObjectId(F_ID), F_ID).toHexString();
    JugadorPartida blancas = toJugadorPartida(doc.get(F_BLANCAS, Document.class), F_BLANCAS);
    JugadorPartida negras = toJugadorPartida(doc.get(F_NEGRAS, Document.class), F_NEGRAS);
    String resultado = requerido(doc.getString(F_RESULTADO), F_RESULTADO);
    String apertura = requerido(doc.getString(F_APERTURA), F_APERTURA);
    int totalMovimientos = requerido(doc.getInteger(F_TOTAL_MOVIMIENTOS), F_TOTAL_MOVIMIENTOS);
    LocalDate fechaFin = LocalDate.parse(requerido(doc.getString(F_FECHA), F_FECHA));

    return new Partida(id, blancas, negras, resultado, apertura, totalMovimientos, fechaFin);
  }

  /**
   * Convierte una lista de documentos en partidas, conservando el orden.
   *
   * @param docs Documentos leídos de la colección.
   * @return Las partidas equivalentes.
   * @throws IllegalStateException si a algún documento le falta un campo obligatorio.
   */
  private static List<Partida> toPartidas(List<Document> docs) {
    List<Partida> partidas = new ArrayList<>(docs.size());
    for (Document doc : docs) {
      partidas.add(toPartida(doc));
    }
    return partidas;
  }

  /**
   * Comprueba que un campo leído de la base de datos exista. Un campo obligatorio ausente indica
   * un documento dañado, no un valor que se pueda adivinar.
   *
   * @param valor Valor leído.
   * @param campo Nombre del campo, para el mensaje de error.
   * @param <T> Tipo del valor.
   * @return El mismo valor, nunca {@code null}.
   * @throws IllegalStateException si {@code valor} es {@code null}. 
   */
  private static <T> T requerido(T valor, String campo) {
    if (valor == null) {
      throw new IllegalStateException("El documento de la partida no tiene el campo '" + campo + "'.");
    }
    return valor;
  }
  
  /**
   * Indica si una excepción de escritura corresponde a una clave duplicada (en este caso, un {@code _id}
   * que ya existe).
   *
   * @param mwe Excepción de escritura de MongoDB.
   * @return {@code true} si el error es por clave duplicada.
   */
  private static boolean esDuplicado(MongoWriteException mwe) {
    return mwe.getError().getCategory() == ErrorCategory.DUPLICATE_KEY;
  }

  /**
   * Valida que el límite de una lectura esté dentro del rango permitido.
   *
   * @param limite Límite pedido.
   * @throws IllegalArgumentException si {@code limite} es menor a 1 o mayor a {@value #MAX_RESULTADOS}.
   */
  private static void validarLimite(int limite) {
    if (limite < 1 || limite > MAX_RESULTADOS) {
      throw new IllegalArgumentException("límite debe estar entre 1 y " + MAX_RESULTADOS + ".");
    }
  }

  /**
   * Muestra las partidas más recientes primero. Como {@code fecha_fin} no tiene hora, se desempata
   * por {@code _id}.
   *
   * @return El criterio de orden.
   */
  private static Bson ordenReciente() {
    return Sorts.orderBy(Sorts.descending(F_FECHA), Sorts.descending(F_ID));
  }

  /*    CRUD    */

  /*    Create    */

  /**
   * Registra una partida nueva. Si se guarda, el {@code id} generado por MongoDB se asigna al
   * objeto recibido.
   *
   * @param partida Partida a registrar.
   * @return {@code true} si se registró; {@code false} si ya existía una partida con ese {@code id}.
   * @throws NullPointerException si {@code partida} es nula.
   * @throws IllegalArgumentException si el id de la partida (si lo tiene) no es un ObjectId válido.
   */
  public boolean registrarPartida(Partida partida) {
    Objects.requireNonNull(partida, "partida no puede ser nula.");

    Document doc = toDocument(partida);
    try {
      this.collection.insertOne(doc);
    } catch (MongoWriteException mwe) {
      if (esDuplicado(mwe)) {
        return false;
      }
      throw mwe;
    }

    partida.setId(doc.getObjectId(F_ID).toHexString());
    return true;
  }

  /**
   * Registra una partida terminada y ajusta el Elo de sus dos jugadores en una sola transacción:
   * o se guardan la partida y los dos cambios de Elo, o no se guarda nada. Así, si el servidor
   * falla a la mitad, no puede quedar una partida registrada sin su cambio de Elo, ni al revés.
   * Si se guarda, el {@code id} generado por MongoDB se asigna al objeto recibido.
   *
   * @param partida Partida terminada a registrar.
   * @param deltaBlancas Cambio de Elo del jugador con blancas (positivo o negativo).
   * @param deltaNegras Cambio de Elo del jugador con negras (positivo o negativo).
   * @return {@code true} si se guardó todo; {@code false}, sin guardar nada, si ya existía una partida
   *         con ese {@code id} o si alguno de los dos jugadores no existe en la colección de jugadores.
   * @throws NullPointerException si {@code partida} es nula.
   * @throws IllegalArgumentException si el id de la partida (si lo tiene) no es un ObjectId válido.
   * @throws IllegalStateException si no se puede obtener la conexión o iniciar la sesión.
   * @throws com.mongodb.MongoException si falla la comunicación con la base de datos o la transacción.
   */
  public boolean registrarPartidaYActualizarElo(Partida partida, int deltaBlancas, int deltaNegras) {
    Objects.requireNonNull(partida, "partida no puede ser nula.");

    Document doc = toDocument(partida);
    String blancas = partida.getBlancas().getUsername();
    String negras = partida.getNegras().getUsername();
    TransactionOptions options = TransactionOptions.builder()
                                                   .writeConcern(WriteConcern.MAJORITY)
                                                   .build();

    try (ClientSession session = MongoConnection.startSession();) {
      session.withTransaction(() -> {
        this.collection.insertOne(session, doc);
        boolean okBlancas = this.jugadorDAO.ajustarElo(session, blancas, deltaBlancas);
        boolean okNegras = this.jugadorDAO.ajustarElo(session, negras, deltaNegras);
        if (!okBlancas || !okNegras) {
          throw new TransaccionRechazada();
        }
        return null;
      }, options);
    } catch (TransaccionRechazada tr) {
      return false;
    } catch (MongoWriteException mwe) {
      if (esDuplicado(mwe)) {
        return false;
      }
      throw mwe;
    }

    partida.setId(doc.getObjectId(F_ID).toHexString());
    return true;
  }

  /*    Read    */

  /**
   * Obtiene las partidas en las que se participó un jugador, ya sea con blancas o con negras, de la
   * más reciente a la más antigua. Cada {@link Partida} trae a ambos jugadores, el marcador, la apertura,
   * los movimientos y la fecha; el color del jugador se deduce comparando su {@code username} con el de
   * {@link Partida#getBlancas()} y {@link Partida#getNegras()}.
   *
   * @param username Nombre de usuario del jugador.
   * @param limite Cantidad máxima de partidas a devolver (de 1 a {@value #MAX_RESULTADOS}).
   * @return Lista con a lo más {@code limite} partidas; vacía si el jugador no tiene ninguna.
   * @throws NullPointerException si {@code username} es nulo.
   * @throws IllegalArgumentException si {@code limite} está fuera del rango permitido.
   * @throws IllegalStateException si a alguna partida guardada le falta un campo obligatorio.
   */
  public List<Partida> obtenerPartidasPorJugador(String username, int limite) {
    Objects.requireNonNull(username, "username no puede ser nulo.");
    validarLimite(limite);

    Bson filter = Filters.or(
                              Filters.eq(P_BLANCAS_USERNAME, username),
                              Filters.eq(P_NEGRAS_USERNAME, username)
                            );
    Bson sort = ordenReciente();
    List<Document> docs = this.collection.find(filter).sort(sort).limit(limite).into(new ArrayList<>());
    return toPartidas(docs);
  }

  /**
   * Obtiene las partidas que terminaron dentro de un rango de fechas (ambos extremos incluidos),
   * de la más reciente a la más antigua. Para una sola fecha, pasa la misma en {@code desde} y 
   * {@code hasta}.
   *
   * @param desde Primera fecha del rango.
   * @param hasta Última fecha del rango.
   * @param limite Cantidad máxima de partidas a devolver (de 1 a {@value #MAX_RESULTADOS}).
   * @return Lista con a lo más {@code limite} partidas; vacía si no hubo ninguna.
   * @throws NullPointerException si {@code desde} o {@code hasta} son nulas.
   * @throws IllegalArgumentException si {@code desde} es posterior a {@code hasta} o si {@code limite}
   *         está fuera del rango permitido.
   * @throws IllegalStateException si a alguna partida guardada le falta un campo obligatorio.
   */
  public List<Partida> obtenerPartidasPorRango(LocalDate desde, LocalDate hasta, int limite) {
    Objects.requireNonNull(desde, "desde no puede ser nula.");
    Objects.requireNonNull(hasta, "hasta no puede ser nula.");
    if (desde.isAfter(hasta)) {
      throw new IllegalArgumentException("desde no puede ser posterior a hasta.");
    }
    validarLimite(limite);

    /* Como se tratan todas las fechas en esta base, se guardan como texto ISO-8601. */
    Bson filter = Filters.and(
                                Filters.gte(F_FECHA, desde.toString()),
                                Filters.lte(F_FECHA, hasta.toString())
                             );
    Bson sort = ordenReciente();
    List<Document> docs = this.collection.find(filter).sort(sort).limit(limite).into(new ArrayList<>());
    return toPartidas(docs);
  }

  /**
   * Cuenta cuántas partidas se jugaron con cada apertura y devuelve las más jugadas.
   *
   * Las aperturas se agrupan por su texto exacto, así que conviene normalizar el nombre antes de guardarlo.
   *
   * @param limite Cantidad máxima de aperturas a devolver (de 1 a {@value #MAX_RESULTADOS}).
   * @return Mapa de apertura a cantidad de partidas, de la más jugada a la menos jugada (si tienen la misma cantidad,
   * se colocan en orden alfabético); vacío si no hay partidas.
   * @throws IllegalArgumentException si {@code limite} está fuera del rango permitido.
   */
  public Map<String, Long> contarPorApertura(int limite) {
    validarLimite(limite);

    Bson group = Aggregates.group("$" + F_APERTURA, Accumulators.sum(F_TOTAL, 1));
    Bson sort = Aggregates.sort(Sorts.orderBy(Sorts.descending(F_TOTAL), Sorts.ascending(F_ID)));
    Bson top = Aggregates.limit(limite);
    List<Document> docs = this.collection.aggregate(Arrays.asList(group, sort, top)).into(new ArrayList<>());

    Map<String, Long> conteo = new LinkedHashMap<>();
    for (Document doc : docs) {
      conteo.put(doc.getString(F_ID), doc.get(F_TOTAL, Number.class).longValue());
    }
    return conteo;
  }

  /**
   * Obtiene las partidas que un jugador terminó en un día concreto (con blancas o con negras), de la más reciente
   * a la más antigua. Es la consulta de "partidas jugadas hoy" del dashboard.
   *
   * @param username Nombre de usuario del jugador.
   * @param fecha Día a consultar.
   * @param limite Cantidad máxima de partidas a devolver (de 1 a {@value #MAX_RESULTADOS}).
   * @return Lista con a lo más {@code limite} partidas; vacía si no jugó ninguna ese día.
   * @throws NullPointerException si {@code username} o {@code fecha} son nulos.
   * @throws IllegalArgumentException si {@code limite} está fuera del rango permitido.
   * @throws IllegalStateException si a alguna partida guardada le falta un campo obligatorio.
   */
  public List<Partida> obtenerPartidasPorJugadorYFecha(String username, LocalDate fecha, int limite) {
    Objects.requireNonNull(username, "username no puede ser nulo.");
    Objects.requireNonNull(fecha, "fecha no puede ser nula.");
    validarLimite(limite);

    Bson filter = Filters.and(
                                Filters.or(
                                            Filters.eq(P_BLANCAS_USERNAME, username),
                                            Filters.eq(P_NEGRAS_USERNAME, username)
                                          ),
                                Filters.eq(F_FECHA, fecha.toString())
                             );
    Bson sort = ordenReciente();
    List<Document> docs = this.collection.find(filter).sort(sort).limit(limite).into(new ArrayList<>());
    return toPartidas(docs);
  }

  /**
   * Calcula cuántas partidas ganó, perdió y empató un jugador. Una partida cuenta como victoria o derrota según el color
   * con el que jugó el jugador ({@link Partida#GANAN_BLANCAS}, {@link Partida#GANAN_NEGRAS}) y como tablas si el resultado
   * es {@link Partida#TABLAS}. Cualquier otro resultado con formato {@code #-#} no se cuenta.
   *
   * @param username Nombre de usuario del jugador.
   * @return Las estadísticas del jugador; todo en cero si no tiene partidas.
   * @throws NullPointerException si {@code username} es nulo.
   * @throws com.mongodb.MongoException si falla la comunicación con la base de datos.
   */
  public EstadisticasJugador obtenerEstadisticas(String username) {
    Objects.requireNonNull(username, "username no puede ser nulo.");

    Document usuario = literal(username);
    Document esBlancas = igual(P_BLANCAS_USERNAME, usuario);
    Document esNegras = igual(P_NEGRAS_USERNAME, usuario);
    Document gananBlancas = igual(F_RESULTADO, Partida.GANAN_BLANCAS);
    Document gananNegras = igual(F_RESULTADO, Partida.GANAN_NEGRAS);

    Document victoria = o(y(esBlancas, gananBlancas), y(esNegras, gananNegras));
    Document derrota = o(y(esBlancas, gananNegras), y(esNegras, gananBlancas));
    Document tablas = igual(F_RESULTADO, Partida.TABLAS);

    Bson match = Aggregates.match(Filters.or(
                                              Filters.eq(P_BLANCAS_USERNAME, username),
                                              Filters.eq(P_NEGRAS_USERNAME, username)
                                            ));
    Bson group = Aggregates.group(null,
                                    Accumulators.sum(F_VICTORIAS, contarSi(victoria)),
                                    Accumulators.sum(F_DERROTAS, contarSi(derrota)),
                                    Accumulators.sum(F_TABLAS, contarSi(tablas))
                                 );
    List<Document> docs = this.collection.aggregate(Arrays.asList(match, group)).into(new ArrayList<>());

    if (docs.isEmpty()) {
      return new EstadisticasJugador(username, 0, 0, 0);
    }
    Document doc = docs.get(0);
    return new EstadisticasJugador(username,
                                   doc.get(F_VICTORIAS, Number.class).longValue(),
                                   doc.get(F_DERROTAS, Number.class).longValue(),
                                   doc.get(F_TABLAS, Number.class).longValue()
                                  );
  }

  /**
   * Cuenta cuántas partidas terminaron cada día dentro de un rango de fechas (ambos extremos incluídos).
   * Pensado para el dashboard de Streamlit donde se muestran las partidas por día.
   *
   * @param desde Primer día del rango.
   * @param hasta último día del rango.
   * @return Mapa de día a cantidad de partidas, del día más antiguo al más reciente. Los días sin partidas no aparecen;
   *         vacío si no hubo ninguna.
   *
   */
  public Map<LocalDate, Long> contarPartidasPorDia(LocalDate desde, LocalDate hasta) {
    Objects.requireNonNull(desde, "desde no puede ser nula.");
    Objects.requireNonNull(hasta, "hasta no puede ser nula.");
    if (desde.isAfter(hasta)) {
      throw new IllegalArgumentException("desde no puede ser posterior a hasta.");
    }
    if (ChronoUnit.DAYS.between(desde, hasta) + 1 > MAX_DIAS_RANGO) {
      throw new IllegalArgumentException("El rango no puede abarcar más de " + MAX_DIAS_RANGO + " días.");
    }

    Bson match = Aggregates.match(Filters.and(
                                                Filters.gte(F_FECHA, desde.toString()),
                                                Filters.lte(F_FECHA, hasta.toString())
                                             ));
    Bson group = Aggregates.group("$" + F_FECHA, Accumulators.sum(F_TOTAL, 1));
    Bson sort = Aggregates.sort(Sorts.ascending(F_ID));
    List<Document> docs = this.collection.aggregate(Arrays.asList(match, group, sort)).into(new ArrayList<>());

    Map<LocalDate, Long> conteo = new LinkedHashMap<>();
    for (Document doc : docs) {
      LocalDate dia = LocalDate.parse(requerido(doc.getString(F_ID), F_FECHA));
      conteo.put(dia, doc.get(F_TOTAL, Number.class).longValue());
    }
    return conteo;
  }

  /*    Expresiones de agregación    */
  
  private static Document literal(String valor) {
    return new Document("$literal", valor);
  }

  private static Document igual(String campo, Object valor) {
    return new Document("$eq", Arrays.asList("$" + campo, valor));
  }

  private static Document y(Document a, Document b) {
    return new Document("$and", Arrays.asList(a, b));
  }

  private static Document o(Document a, Document b) {
    return new Document("$or", Arrays.asList(a, b));
  }

  private static Document contarSi(Document condicion) {
    return new Document("$cond", Arrays.asList(condicion, 1, 0));
  }

  /*    Update    */

  /**
   * Reemplaza el nombre de un jugador por un nombre genérico en todas sus partidas, para que al eliminar
   * su cuenta no quede su identidad en el historial. Las partidas se conservan, de modo que el historial
   * de sus rivales no se pierde. Con blancas se usa {@value #ELIMINADO_BLANCAS} y con negras {@value #ELIMINADO_NEGRAS};
   * son distintos para que una partida entre dos jugadores eliminados siga teniendo dos nombres diferentes.
   *
   * Se recomienda llamarlo antes de borrar al jugador de la colección {@code jugadores}. Son dos actualizaciones separadas.
   *
   * @param username Nombre de usuario del jugador que se elimina.
   * @return Cantidad de partidas modificadas.
   * @throws NullPointerException si {@code username} es nulo.
   * @throws IllegalArgumentException si {@code username} es un nombre reservado (checar {@link Jugador#esUsernameReservado(String)}).
   */
  public long anonimizarJugador(String username) {
    Objects.requireNonNull(username, "username no puede ser nulo.");
    if (Jugador.esUsernameReservado(username)) {
      throw new IllegalArgumentException("username es un nombre reservado.");
    }

    Bson filterBlancas = Filters.eq(P_BLANCAS_USERNAME, username);
    Bson updateBlancas = Updates.set(P_BLANCAS_USERNAME, ELIMINADO_BLANCAS);
    UpdateResult resultBlancas = this.collection.updateMany(filterBlancas, updateBlancas);

    Bson filterNegras = Filters.eq(P_NEGRAS_USERNAME, username);
    Bson updateNegras = Updates.set(P_NEGRAS_USERNAME, ELIMINADO_NEGRAS);
    UpdateResult resultNegras = this.collection.updateMany(filterNegras, updateNegras);

    return resultBlancas.getModifiedCount() + resultNegras.getModifiedCount();
  }

  /**
   * Señal interna para cancelar la transacción de {@link #registrarPartidaYActualizarElo(Partida, int, int)} cuando un jugador
   * no existe. Se lanza dentro de la transacción para que MongoDB la deshaga y se atrapa fuera para devolver {@code false};
   * nunca sale de esta clase.
   */
  private static final class TransaccionRechazada extends RuntimeException {
    private static final long serialVersionUID = 1L;

    TransaccionRechazada() {
      super("La transacción se canceló porque un jugador no existe.", null, false, false);
    }
  }
}
