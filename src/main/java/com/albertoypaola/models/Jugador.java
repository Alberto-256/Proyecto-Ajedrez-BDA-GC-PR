/* Nota: Se contó con ayuda de Claude para realizar los javadocs y las validaciones. */
package com.albertoypaola.models;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Representa a un jugador registrado en la plataforma de ajedrez.
 * Molde de la colección 'jugadores' en MongoDB.
 *
 * La conversión desde y hacia MongoDB es responsabilidad del DAO.
 *
 * @author Paola
 */
public class Jugador {
  /** Elo mínimo permitido. */
  private static final int ELO_MINIMO = 0;
  /**
   * Prefijo reservado para los nombres que sustituyen a jugadores eliminados en las partidas
   * (por ejemplo, {@code [eliminado-blancas]}). Ningún jugador puede tener un {@code username}
   * que empiece con este prefijo.
   */
  public static final String PREFIJO_RESERVADO = "[eliminado";
  
  /** Identificador generado por MongoDB ({@code null} si el jugador aún no se guarda). */
  private String id;
  /** Nombre de usuario único del jugador. */
  private String username;
  /** Hash de la contraseña. */
  private String passwordHash;
  /** Puntuación Elo actual del jugador. */
  private int eloActual;
  /** Fecha en que el jugador se registró en la plataforma. */
  private LocalDate fechaRegistro;

  /**
   * Constructor vacío estándar para compatibilidad con serializadores JSON y para pruebas.
   */
  public Jugador() {
  
  }

  /**
   * Crea un jugador nuevo que aún no existe en la base de datos.
   * La fecha de registro se asigna automáticamente al día de la creación.
   *
   * @param username Nombre del jugador.
   * @param passwordHash Hash de la contraseña del jugador.
   * @param elo Puntuación Elo inicial del jugador.
   * @throws NullPointerException si {@code username} o {@code passwordHash} son nulos.
   * @throws IllegalArgumentException si {@code username} está vacío o {@code elo} es negativo.
   */
  public Jugador(String username, String passwordHash, int elo) {
    this.username = validarUsername(username);
    this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash no puede ser nulo.");
    this.eloActual = validarElo(elo);
    this.fechaRegistro = LocalDate.now();
  }

  /**
   * Construye un jugador existente recuperado desde la base de datos.
   *
   * @param id Identificador único.
   * @param username Nombre del jugador.
   * @param passwordHash Hash de la contraseña del jugador.
   * @param elo Puntuación Elo registrada al momento de la consulta.
   * @param fechaRegistro Fecha original de registro en el sistema.
   * @throws NullPointerException si algún parámetro de tipo objeto es nulo.
   * @throws IllegalArgumentException si {@code username} está vacío o {@code elo} es negativo.
   */
  public Jugador(String id, String username, String passwordHash, int elo, LocalDate fechaRegistro) {
    this.id = Objects.requireNonNull(id, "id no puede ser nulo.");
    this.username = validarUsername(username);
    this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash no puede ser nulo.");
    this.eloActual = validarElo(elo);
    this.fechaRegistro = Objects.requireNonNull(fechaRegistro, "fechaRegistro no puede ser nula.");
  }

  /*    Getters    */
  
  /**
   * Obtiene el identificador del jugador en MongoDB.
   *
   * @return El id del documento o {@code null} si aún no existe en la base de datos. 
   */
  public String getId() {
    return this.id;
  }

  /**
   * Obtiene el nombre de usuario del jugador.
   *
   * @return El nombre de usuario registrado en el campo {@code username}.
   */
  public String getUsername() {
    return this.username;
  }

  /**
   * Obtiene el hash de la contraseña del jugador.
   *
   * @return El hash registrado en el campo {@code passwordHash}.
   */
  public String getPasswordHash() {
    return this.passwordHash;
  }

  /**
   * Obtiene la puntuación Elo actual del jugador.
   *
   * @return El Elo registrado en el campo {@code eloActual}.
   */
  public int getEloActual() {
    return this.eloActual;
  }

  /**
   * Obtiene la fecha en la que se registró el jugador.
   *
   * @return La fecha registrada en el campo {@code fechaRegistro}.
   */
  public LocalDate getFechaRegistro() {
    return this.fechaRegistro;
  }

  /*    Setters    */
  
  /**
   * Asigna el identificador generado por MongoDB al jugador.
   *
   * @param id Identificador único del documento.
   */
  public void setId(String id) {
    this.id = id;
  }

  /**
   * Actualiza el nombre de usuario del jugador.
   *
   * @param username Nuevo nombre de usuario del jugador.
   * @throws NullPointerException si {@code username} es nulo.
   * @throws IllegalArgumentException si {@code username} está vacío o es un nombre reservado.
   */
  public void setUsername(String username) {
    this.username = validarUsername(username);
  }

  /**
   * Actualiza el hash de la contraseña del jugador.
   *
   * @param passwordHash Nuevo hash de la contraseña.
   * @throws NullPointerException si {@code passwordHash} es nulo.
   */
  public void setPasswordHash(String passwordHash) {
    this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash no puede ser nulo.");
  }

  /**
   * Actualiza la puntuación Elo del jugador.
   *
   * @param eloActual Nueva puntuación Elo que se asignará al jugador.
   * @throws IllegalArgumentException si {@code eloActual} es negativo.
   */
  public void setEloActual(int eloActual) {
    this.eloActual = validarElo(eloActual);
  }

  /**
   * Establece la fecha de registro del jugador.
   * Utilizado para reconstruir un jugador existente desde la base de datos y conservar su fecha original.
   *
   * @param fechaRegistro Fecha en que el jugador se registró en el sistema.
   */
  public void setFechaRegistro(LocalDate fechaRegistro) {
    this.fechaRegistro = fechaRegistro;
  }

  /*    Validaciones internas    */

  /**
   * Indica si un nombre de usuario está reservado para los jugadores eliminados.
   * Ningún jugador puede registrarse con ellos.
   *
   * @param username Nombre de usuario a comprobar.
   * @return {@code true} si el nombre empieza con {@value #PREFIJO_RESERVADO}; {@code false} si no
   *         o si es {@code null}.
   */
  public static boolean esUsernameReservado(String username) {
    return username != null && username.startsWith(PREFIJO_RESERVADO);
  }

  private static String validarUsername(String username) {
    Objects.requireNonNull(username, "username no puede ser nulo.");
    if (username.isBlank()) {
      throw new IllegalArgumentException("username no puede estar vacío.");
    }
    if (esUsernameReservado(username)) {
      throw new IllegalArgumentException("username no puede empezar con " + PREFIJO_RESERVADO + ".");
    }
    return username;
  }

  private static int validarElo(int elo) {
    if (elo < ELO_MINIMO) {
      throw new IllegalArgumentException("El Elo no puede ser menor a " + ELO_MINIMO + ".");
    }
    return elo;
  }

  /*    Object    */

  /**
   * Dos jugadores son iguales si tienen el mismo {@code username}.
   *
   * @param obj Objeto a comparar.
   * @return {@code true} si representan al mismo jugador.
   */
  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }

    if (!(obj instanceof Jugador)) {
      return false;
    }

    Jugador other = (Jugador) obj;
    return Objects.equals(this.username, other.username);
  }

  @Override
  public int hashCode() {
    return Objects.hash(this.username);
  }
  
  /**
   * Representación en texto del jugador.
   *
   * @return Cadena con id, username, Elo y fecha de registro.
   */
  @Override
  public String toString() {
    return "Jugador{id=" + this.id
         + ", username=" + this.username
         + ", eloActual=" + this.eloActual
         + ", fechaRegistro=" + this.fechaRegistro
         + "}";
  }
}
