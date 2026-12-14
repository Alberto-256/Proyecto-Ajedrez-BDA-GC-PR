/* Nota: Se contó con ayuda de Claude para realizar los javadocs y la conexión a la base de datos. */
package com.albertoypaola.db;

import java.io.FileInputStream;
import java.util.Properties;

import java.io.FileNotFoundException;
import java.io.IOException;

import org.bson.Document;

import com.mongodb.MongoException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;

/**
 * Punto único de acceso a la base de datos MongoDB.
 *
 * Mantiene un solo {@link MongoClient} compartido (está pensado para reutilizarse) y entrega la {@link MongoDatabase}
 * a los DAO mediante {@link #getDatabase()}. La conexión se crea la primera vez que se pide la base y se libera con
 * {@link #close()}.
 *
 * Configuración.
 * > Cada valor se busca primero en una variable de entorno y, si no existe, en el archivo {@code config.properties} del
 *   directorio de trabajo:
 *    -> {@code MONGO_URI}: cadena de conexión, por ejemplo:
 *                          {@code mongodb://usuario:contrasena@host:27017/?authSource=admin}.
 *    -> {@code DB_NAME}: nombre de la base de datos.
 *
 * @author Paola
 */
public final class MongoConnection {
  /** Nombre del archivo de configuración local. */
  private static final String CONFIG_FILE = "config.properties";
  /** Clave de la cadena de conexión (puede ser variable de entorno o propiedad). */
  private static final String KEY_URI = "MONGO_URI";
  /** Clave del nombre de la base de datos (puede ser variable de entorno o propiedad). */
  private static final String KEY_DB_NAME = "DB_NAME";

  /** Cliente compartido. Solo se lee o modifica dentro de un bloque sincronizado. */
  private static MongoClient client;
  /** Base de datos compartida. Es {@code volatile} para la comprobación rápida sin bloqueo. */
  private static volatile MongoDatabase database;

  /** Clase de utilidad: no se puede instanciar. */
  private MongoConnection() {
  
  }

  /**
   * Obtiene un valor de configuración. Busca primero en la variable de entorno con ese nombre y,
   * si no existe o está vacía, en {@code config.properties}.
   *
   * @param key Nombre de la variable de entorno o propiedad.
   * @return El valor encontrado, sin espacios al inicio ni al final.
   * @throws IllegalStateException si el valor no existe en ninguna fuente o el archivo no se puede leer.
   */
  private static String getConfig(String key) {
    String value = System.getenv(key);
    if (value == null || value.isBlank()) {
      value = loadFromFile(key);
    }
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("Falta la configuración '" + key + "' (variable de entorno o " + CONFIG_FILE + ").");
    }
    return value.trim();
  }

  /**
   * Lee una propiedad del archivo {@code config.properties}.
   *
   * @param key Nombre de la propiedad.
   * @return El valor de la propiedad, o {@code null} si el archivo o la propiedad no existen.
   * @throws IllegalStateException si el archivo existe pero no se puede leer.
   */
  private static String loadFromFile(String key) {
    Properties props = new Properties();
    try (FileInputStream fis = new FileInputStream(CONFIG_FILE);) {
      props.load(fis);
    } catch (FileNotFoundException fnfe) {
      return null;
    } catch (IOException ioe) {
      throw new IllegalStateException("No se pudo leer " + CONFIG_FILE + ".", ioe);
    }
    return props.getProperty(key);
  }

  /**
   * Crea el cliente, selecciona la base de datos y verifica con un {@code ping} que el servidor responde.
   * Si algo falla, cierra el cliente para no dejar conexiones abiertas.
   *
   * @return La base de datos lista para usarse.
   * @throws IllegalStateException si falta configuración, el formato es inválido o no hay conexión.
   */
  private static MongoDatabase connect() {
    String uri = getConfig(KEY_URI);
    String dbName = getConfig(KEY_DB_NAME);

    MongoClient newClient = null;
    try {
      newClient = MongoClients.create(uri);
      MongoDatabase db = newClient.getDatabase(dbName);
      db.runCommand(new Document("ping", 1));
      client = newClient;
      return db;
    } catch (IllegalArgumentException iae) {
      closeQuietly(newClient);
      throw new IllegalStateException(
        "MONGO_URI o DB_NAME no tienen un formato válido "
        + "(la URI debe empezar con mongodb:// o mongodb+srv://)."
      );
    } catch (MongoException me) {
      closeQuietly(newClient);
      throw new IllegalStateException("No se pudo conectar a la base de datos '" + dbName + "'.", me);
    }
  }

  /**
   * Cierra un cliente si no es {@code null}.
   *
   * @param toClose Cliente a cerrar (puede ser {@code null}).
   */
  private static void closeQuietly(MongoClient toClose) {
    if (toClose != null) {
      toClose.close();
    }
  }
  
  /**
   * Obtiene la base de datos compartida, conectándose la primera vez que se llama. Es seguro llamarla
   * desde varios hilos: solo se crea un cliente.
   *
   * @return La base de datos configurada en {@code DB_NAME}; nunca {@code null}.
   * @throws IllegalStateException si falta configuración, el formato es inválido o no se logra conectar
   *         al servidor.
   */
  public static MongoDatabase getDatabase() {
    MongoDatabase db = database;
    if (db == null) {
      synchronized (MongoConnection.class) {
        db = database;
        if (db == null) {
          db = connect();
          database = db;
        }
      }
    }
    return db;
  }

  /**
   * Inicia una sesión de cliente, necesaria para ejecutar varias operaciones dentro de una transacción.
   * Si todavía no hay conexión, se abre.
   *
   * @return Una sesión nueva.
   * @throws IllegalStateException si falta configuración, el formato es inválido, no se logra conectar al
   *         servidor o la conexión se cerró mientras se iniciaba la sesión.
   */
  public static ClientSession startSession() {
    getDatabase(); // Se asegura que el cliente exista.
    synchronized (MongoConnection.class) {
      if (client == null) {
        throw new IllegalStateException("La conexión a la base de datos está cerrada.");
      }
      return client.startSession();
    }
  }

  /**
   * Cierra la conexión y libera sus recursos. Una llamada posterior a {@link #getDatabase()} abre una
   * conexión nueva. Si no hay conexión abierta, no hace nada.
   */
  public static void close() {
    synchronized (MongoConnection.class) {
      closeQuietly(client);
      client = null;
      database = null;
    }
  }
}
