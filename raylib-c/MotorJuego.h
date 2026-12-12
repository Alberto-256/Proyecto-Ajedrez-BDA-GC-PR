#ifndef MOTOR_JUEGO_H
#define MOTOR_JUEGO_H

#include <stdbool.h>
#include <stdio.h>
#define MAX_MOVS 300

typedef enum{
    P_NINGUNA,
    P_PAWN,
    P_KNIGHT,
    P_BISHOP,
    P_ROOK,
    P_QUEEN,
    P_KING
} TipoPieza;

typedef enum{
    C_NADA,
    C_BLANCO,
    C_NEGRO
} PiezaColor;

typedef struct{
    TipoPieza tipo;
    PiezaColor Color;
    bool hasMoved;
} Pieza;

typedef enum{
    G_ENPROGRESO,
    G_JAQUE,
    G_JAQUEMATE,
    G_EMPATE
} JuegoResultado;

typedef struct {
    Pieza tablero[8][8];
    PiezaColor turno;
    JuegoResultado resultado;
    char historial[MAX_MOVS][10];
    int enPassantRow;
    int enPassantCol;
    int numMovs;
} JuegoAjedrez;

bool estaEnRango(int r, int c);
void empezarJuego(JuegoAjedrez *juego);
bool esCaminoLibre(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC);
bool esPseudoLegal(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC);
bool esCasillaAtacada(JuegoAjedrez *juego, int csR, int csC, PiezaColor porColor);
bool estaReyEnjaque(JuegoAjedrez *juego, PiezaColor reyColor);
void aplicarMov(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC);
bool esMovLegal(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC);
bool hacerMovimiento(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC);
void obtenerMovLegales(JuegoAjedrez *juego, int r, int c, bool espaciosValidos[8][8]);
bool tieneMovLegales(JuegoAjedrez *juego) ;
void generarPGN(JuegoAjedrez *juego, char *salida, size_t tam);
char* resultadoPGN(JuegoAjedrez *juego);
void notacionMov(JuegoAjedrez *j, int fR, int fC, int tR, int tC, char *out);

#endif