package com.albertoypaola.models;

import java.time.LocalDate;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Representa una partida registrada en la plataforma de ajedrez.
 * Molde de la colección 'partidas' en MongoDB.
 *
 * La conversión desde y hacia MongoDB es responsabilidad del DAO.
 *
 * @author Paola
 */
public class Partida {
  /** Formato válido del resultado: número, guión y número. */
  private static final Pattern FORMATO_RESULTADO = Pattern.compile("\\d+-\\d+");
  
  /** Identificador generado por MongoDB ({@code null} si la partida aún no se guarda). */
  private String id;
  /** Datos embebidos del jugador con piezas blancas al momento de la partida. */
  private JugadorPartida blancas;
  /** Datos embebidos del jugador con piezas negras al momento de la partida. */
  private JugadorPartida negras;
  /** Desenlace oficial de la partida en formato {@code #-#} (por ejemplo, {@code 1-0}. */
  private String resultado;
  /** Nombre de la apertura jugada. */
  private String apertura;
  /** Cantidad total de turnos realizados en la partida. */
  private int totalMovimientos;
  /** Fecha en que finalizó la partida. */
  private LocalDate fechaFin;

  /**
   * Constructor vacío estándar para compatibilidad con serializadores JSON y para pruebas.
   */
  public Partida() {
  
  }

  /**
   * Construye una nueva partida recién finalizada asignando la fecha actual del sistema.
   *
   * @param blancas Participante con piezas blancas.
   * @param negras Participante con piezas negras.
   * @param resultado Desenlace de la partida en formato {@code #-#}.
   * @param apertura Nombre de la apertura ejecutada.
   * @param totalMovimientos Número total de movimientos realizados.
   * @throws NullPointerException si algún parámetro de tipo objeto es {@code null}.
   * @throws IllegalArgumentException si el resultado no tiene el formato {@code #-#}, la apertura está vacía, 
   *         los movimientos son menores o iguales a cero o ambos jugadores tienen el mismo nombre de usuario.
   */
  public Partida(JugadorPartida blancas, JugadorPartida negras, String resultado, String apertura, int totalMovimientos) {
    this.blancas = copiar(blancas, "blancas");
    this.negras = copiar(negras, "negras");
    validarJugadoresDistintos(this.blancas, this.negras);
    this.resultado = validarResultado(resultado);
    this.apertura = validarApertura(apertura);
    this.totalMovimientos = validarMovimientos(totalMovimientos);
    this.fechaFin = LocalDate.now();
  }

  /**
   * Construye una partida existente recuperada desde la base de datos.
   *
   * @param id Identificador único.
   * @param blancas Participante con piezas blancas.
   * @param negras Participante con piezas negras.
   * @param resultado Desenlace de la partida en formato {@code #-#}.
   * @param apertura Nombre de la apertura ejecutada.
   * @param totalMovimientos Número total de movimientos realizados.
   * @param fechaFin Fecha en que concluyó la partida.
   * @throws NullPointerException si algún parámetro de tipo objeto es {@code null}.
   * @throws IllegalArgumentException si el resultado no tiene el formato {@code #-#}, la apertura está vacía,
             los movimientos son menores o iguales a cero, ambos jugadores tienen el mismo nombre de usuario o
             la fecha es futura.
   */
  public Partida(String id, JugadorPartida blancas, JugadorPartida negras, String resultado, String apertura, int totalMovimientos, LocalDate fechaFin) {
    this.id = Objects.requireNonNull(id, "id no puede ser nulo.");
    this.blancas = copiar(blancas, "blancas");
    this.negras = copiar(negras, "negras");
    validarJugadoresDistintos(this.blancas, this.negras);
    this.resultado = validarResultado(resultado);
    this.apertura = validarApertura(apertura);
    this.totalMovimientos = validarMovimientos(totalMovimientos);
    this.fechaFin = validarFecha(fechaFin);
  }

  /*    Getters    */

  /**
   * Obtiene el identificador de la partida en MongoDB.
   *
   * @return El id del documento o {@code null} si aún no existe en la base de datos.
   */
  public String getId() {
    return this.id;
  }

  /**
   * Obtiene una copia de los datos del jugador con piezas blancas.
   *
   * @return Copia del participanete con piezas blancas, o {@code null} si aún no se asigna.
   */
  public JugadorPartida getBlancas() {
    return this.blancas == null ? null : new JugadorPartida(this.blancas.getUsername(), this.blancas.getElo());
  }

  /**
   * Obtiene una copia de los datos del jugador con piezas negras.
   *
   * @return Copia del participanete con piezas negras, o {@code null} si aún no se asigna.
   */
  public JugadorPartida getNegras() {
    return this.negras == null ? null : new JugadorPartida(this.negras.getUsername(), this.negras.getElo());
  }

  /**
   * Obtiene el resultado de la partida.
   *
   * @return El resultado en formato {@code #-#}.
   */
  public String getResultado() {
    return this.resultado;
  }

  /**
   * Obtiene el nombre de la apertura jugada.
   *
   * @return El nombre registrado en el campo {@code apertura}.
   */
  public String getApertura() {
    return this.apertura;
  }

  /**
   * Obtiene la cantidad total de movimientos de la partida.
   *
   * @return El número registrado en el campo {@code totalMovimientos}.
   */
  public int getTotalMovimientos() {
    return this.totalMovimientos;
  }

  /**
   * Obtiene la fecha en que finalizó la partida.
   *
   * @return La fecha registrada en el campo {@code fechaFin}.
   */
  public LocalDate getFechaFin() {
    return this.fechaFin;
  }
  
  /*    Setters    */

  /**
   * Asigna el identificador generado por MongoDB a la partida.
   *
   * @param id Identificador único del documento.
   */
  public void setId(String id) {
    this.id = id;
  }

  /**
   * Establece el jugador con piezas blancas. Se guarda una copia del objeto recibido.
   *
   * @param blancas Participante con piezas blancas.
   * @throws NullPointerException si {@code blancas} es {@code null}.
   * @throws IllegalArgumentException si tiene el mismo nombre de usuario que el jugador de negras.
   */
  public void setBlancas(JugadorPartida blancas) {
    JugadorPartida copy = copiar(blancas, "blancas");
    if (this.negras != null) {
      validarJugadoresDistintos(copy, this.negras);
    }
    this.blancas = copy;
  }

  /**
   * Establece el jugador con piezas negras. Se guarda una copia del objeto recibido.
   *
   * @param negras Participante con piezas negras.
   * @throws NullPointerException si {@code negras} es {@code null}.
   * @throws IllegalArgumentException si tiene el mismo nombre de usuario que el jugador de blancas.
   */
  public void setNegras(JugadorPartida negras) {
    JugadorPartida copy = copiar(negras, "negras");
    if (this.blancas != null) {
      validarJugadoresDistintos(this.blancas, copy);
    }
    this.negras = copy;
  }

  /**
   * Establece el resultado de la partida.
   *
   * @param resultado Desenlace en formato {@code #-#}.
   * @throws NullPointerException si {@code resultado} es {@code null}.
   * @throws IllegalArgumentException si no tiene el formato {@code #-#}.
   */
  public void setResultado(String resultado) {
    this.resultado = validarResultado(resultado);
  }

  public void setApertura(String apertura) {
    this.apertura = apertura;
  }

  public void setTotalMovimientos(int totalMovimientos) {
    this.totalMovimientos = totalMovimientos;
  }

  public void setFechaFin(LocalDate fechaFin) {
    this.fechaFin = fechaFin;
  }
}
