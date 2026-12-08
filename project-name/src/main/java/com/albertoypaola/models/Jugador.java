import java.time.LocalDate;

public class Jugador {
  private String id;
  private String username;
  private String password;
  private int elo_actual;
  private LocalDate fecha_registro;

  public Jugador() {
  
  }

  public Jugador(String username, String password, int elo) {
    this.username = username;
    this.password = password;
    this.elo_actual = elo;
    this.fecha_registro = LocalDate.now();
  }

  public Jugador(String id, String username, String password, int elo, LocalDate fecha_registro) {
    this.id = id;
    this.username = username;
    this.password = password;
    this.elo_actual = elo;
    this.fecha_registro = fecha_registro;
  }

  // Getters
  public String getID() {
    return this.id;
  }

  public String getUsername() {
    return this.username;
  }

  public String getPassword() {
    return this.password;
  }

  public int getElo() {
    return this.elo_actual;
  }

  public LocalDate getFechaRegistro() {
    return this.fecha_registro;
  }

  // Setters
  public void setID(String id) {
    this.id = id;
  }
  
  public void setUsername(String new_user) {
    this.username = new_user;
  }

  public void setPassword(String new_password) {
    this.password = new_password;
  }

  public void setElo(int new_elo) {
    this.elo_actual = new_elo;
  }

  public void setFechaRegistro(LocalDate new_fecha) {
    this.fecha_registro = new_fecha;
  }
}
