/* Nota: Se contó con ayuda de Claude para realizar los javadocs y las validaciones. */
package com.albertoypaola.models;

import java.util.Objects;

/**
 * Representa los datos de un jugador dentro de una partida específica.
 * Funciona como un subdocumento embebido dentro de {@link Partida} para conservar el nombre de usuario
 * y el puntaje Elo que tenía el participante al momento de jugar, sin depender de consultas adicionales
 * a la colección de jugadores.
 *
 * @author Paola
 */
public class JugadorPartida {
  /** Elo mínimo permitido. */
  private static final int ELO_MINIMO = 0;
  
  /** Nombre de usuario del jugador que participó en la partida. */
  private String username;
  /** Puntuación Elo que poseía el jugador al momento de disputar la partida. */
  private int elo;

  /**
   * Constructor vacío estándar para compatibilidad con serializadores JSON y para pruebas.
   */
  public JugadorPartida() {
  
  }

  /**
   * Crea el registro de un participante con el Elo que tenía al momento de la partida.
   *
   * @param username Nombre de usuario del jugador.
   * @param elo Puntuación Elo del jugador al disputar la partida.
   * @throws NullPointerException si {@code username} es nulo.
   * @throws IllegalArgumentException si {@code username} está vacío o {@code elo} es negativo.
   */
  public JugadorPartida(String username, int elo) {
    this.username = validarUsername(username);
    this.elo = validarElo(elo);
  }

  /*    Getters    */

  /**
   * Obtiene el nombre de usuario del participante.
   *
   * @return El nombre de usuario registrado en el campo {@code username}.
   */
  public String getUsername() {
    return this.username;
  }

  /**
   * Obtiene la puntuación Elo del participante en esa partida.
   *
   * @return El Elo registrado en el campo {@code elo}.
   */
  public int getElo() {
    return this.elo;
  }
  
  /*    Setters    */

  /**
   * Establece el nombre de usuario del participante.
   *
   * @param username Nuevo nombre de usuario del participante.
   * @throws NullPointerException si {@code username} es nulo.
   * @throws IllegalArgumentException si {@code username} está vacío.
   */
  public void setUsername(String username) {
    this.username = validarUsername(username);
  }

  /**
   * Establece la puntuación Elo del participante en la partida.
   *
   * @param elo Nueva puntuación Elo que se asignará al participante.
   * @throws IllegalArgumentException si {@code elo} es negativo.
   */
  public void setElo(int elo) {
    this.elo = validarElo(elo);
  }

  /*    Validaciones internas    */

  private static String validarUsername(String username) {
    Objects.requireNonNull(username, "username no puede ser nulo.");
    if (username.isBlank()) {
      throw new IllegalArgumentException("username no puede estar vacío.");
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
   * Dos jugadores son iguales si tienen el mismo {@code username} y el mismo {@code elo}.
   *
   * @param obj Objeto a comparar.
   * @return {@code true} si ambos representan al mismo participante con el mismo Elo.
   */
  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }

    if (!(obj instanceof JugadorPartida)) {
      return false;
    }

    JugadorPartida other = (JugadorPartida) obj;
    return this.elo == other.elo && Objects.equals(this.username, other.username);
  }

  @Override
  public int hashCode() {
    return Objects.hash(this.username, this.elo);
  }

  /**
   * Representación en texto del participante.
   *
   * @return Cadena con el username y el Elo.
   */
  @Override
  public String toString() {
    return "JugadorPartida{username=" + this.username
         + ", elo=" + this.elo
         + "}";
  }
}
