#include "MotorJuego.h"
#include <stdlib.h>
#include <string.h>

bool estaEnRango(int r, int c){
    return (r >=0 && r <8) && (c >= 0 && c < 8);
}

void empezarJuego(JuegoAjedrez *juego){
    memset(juego, 0, sizeof(JuegoAjedrez));
    juego->turno = C_BLANCO;
    juego->resultado = G_ENPROGRESO;
    juego->enPassantRow = -1;
    juego->enPassantCol = -1;

    TipoPieza parteTrasera[8] = {
        P_ROOK, P_KNIGHT, P_BISHOP, P_QUEEN, P_KING, P_BISHOP, P_KNIGHT, P_ROOK};

    for(int i = 0; i < 8; i++){
        //piezas blancas
        juego->tablero[0][i] = (Pieza) {parteTrasera[i], C_NEGRO, false};
        juego->tablero[1][i] = (Pieza) {P_PAWN, C_NEGRO, false};
        //piezas negras
        juego->tablero[7][i] = (Pieza) {parteTrasera[i], C_BLANCO, false};
        juego->tablero[6][i] = (Pieza) {P_PAWN, C_BLANCO, false};
    }
    
}

bool esCaminoLibre(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC){
    int dr = (toR > fromR)?1: ((toR<fromR)?-1:0); 
    int dc = (toC > fromC)?1: ((toC<fromC)?-1:0);

    int r = fromR + dr;
    int c= fromC + dc;

    while( r != toR || c != toC){
        if(juego->tablero[r][c].tipo != P_NINGUNA) return false;
        r += dr;
        c+= dc;
    }
    return true;
}

bool esPseudoLegal(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC){
    if(!estaEnRango(fromR, fromC) || !estaEnRango(toR, toC)) return false;
    if(fromR == toR && fromC == toC) return false;

    Pieza p = juego->tablero[fromR][fromC];
    Pieza objetivo = juego->tablero[toR][toC];

    if(p.tipo == P_NINGUNA || objetivo.Color == p.Color )return false;

    int dr = toR-fromR;
    int dc = toC-fromC;

    int absR = abs(dr);
    int absC = abs(dc);

    switch(p.tipo){
        case P_PAWN:
            int dir = (p.Color == C_BLANCO)? -1: 1;
            int iniR = (p.Color == C_BLANCO)? 6: 1;

            //Avanze hacia adelante
            if(dc == 0 && objetivo.tipo == P_NINGUNA){
                if(dr == dir) return true;
                if(fromR == iniR && dr == 2 * dir && juego->tablero[fromR + dir][fromC].tipo == P_NINGUNA){
                    return true;
                }
            }
            //enPassant
            if(absC == 1 && dr == dir){
                if(objetivo.tipo != P_NINGUNA && objetivo.Color != p.Color) return true;
                if(toR == juego->enPassantRow && toC == juego->enPassantCol) return true;
            }
            return false;

        case P_KNIGHT:
            return (absR == 2 && absC == 1) || (absR == 1 && absC == 2);
        case P_BISHOP:
            return (absR == absC) && esCaminoLibre(juego, fromR, fromC, toR, toC);
        case P_ROOK:
            return (dr == 0 || dc == 0) && esCaminoLibre(juego, fromR, fromC, toR, toC);
        case P_QUEEN:
            return (absR == absC || dr == 0 || dc == 0) && esCaminoLibre(juego, fromR, fromC, toR, toC);
        case P_KING:
            if(absR <= 1 && absC <= 1) return true;
            if(!p.hasMoved && dr == 0 && absC == 2){
                int rookCol = (dc > 0)? 7 : 0;
                Pieza rook = juego->tablero[fromR][rookCol];
                if(rook.tipo == P_ROOK && rook.Color == p.Color && !rook.hasMoved){
                    return esCaminoLibre(juego, fromR, fromC, fromR, rookCol);
                }

            }
            return false;
        default: return false;
    }
}

bool esCasillaAtacada(JuegoAjedrez *juego, int csR, int csC, PiezaColor porColor){
    for(int r= 0; r<8; r++){
        for(int c= 0; c<8; c++){

            Pieza atacante = juego->tablero[r][c];
            if(atacante.Color == porColor){
                if(atacante.tipo == P_PAWN){
                    int dir = (porColor == C_BLANCO)? -1: 1;
                    if(r+dir == csR && abs(c-csC) == 1) return true;
                } else if(esPseudoLegal(juego,r,c,csR,csC)){
                    return true;
                }
            }
        }
    }
    return false;
}

bool estaReyEnjaque(JuegoAjedrez *juego, PiezaColor reyColor){
    PiezaColor enemigo = (reyColor == C_BLANCO) ? C_NEGRO: C_BLANCO;
    for(int r= 0; r<8; r++){
        for(int c= 0; c<8; c++){
            if(juego->tablero[r][c].tipo == P_KING && juego->tablero[r][c].Color == reyColor){
                return esCasillaAtacada(juego,r,c,enemigo);
            }
        }
    }
    return false;
}

void aplicarMov(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC){
    Pieza p = juego->tablero[fromR][fromC];

    //enpassant
    if(p.tipo == P_PAWN && toR == juego->enPassantRow && toC == juego->enPassantCol){
        juego->tablero[fromR][toC] = (Pieza){P_NINGUNA, C_NADA, false};
    }

    //Enroque
    if(p.tipo == P_KING && abs(toC - fromC) == 2){
        int rookFromC = (toC > fromC) ? 7 : 0;
        int rookToC = (toC > fromC) ? 5 : 3;
        juego->tablero[fromR][rookToC] = juego->tablero[fromR][rookFromC];
        juego->tablero[fromR][rookToC].hasMoved = true;
        juego->tablero[fromR][rookFromC] = (Pieza){P_NINGUNA, C_NADA, false};        
    }
    //actualizar enpassant
    if(p.tipo == P_PAWN && abs(toR - fromR) == 2){
        juego->enPassantRow = (fromR + toR) / 2;
        juego->enPassantCol = fromC;
    }else{
        juego->enPassantRow = -1;
        juego->enPassantCol = -1;
    }

    //De momento coronar directo a reina
    if(p.tipo == P_PAWN && (toR == 0 || toR == 7)){
        p.tipo = P_QUEEN;
    }

    p.hasMoved = true;
    juego->tablero[toR][toC] = p;
    juego->tablero[fromR][fromC] = (Pieza){P_NINGUNA,C_NADA,false};
}

bool esMovLegal(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC){
    Pieza p = juego->tablero[fromR][fromC];
    if(p.Color != juego->turno) return false;
    if(!esPseudoLegal(juego, fromR, fromC,toR,toC)) return false;

    //El rey no pasa por jaque en enroque
    if(p.tipo == P_KING && abs(toC - fromC) == 2){
        PiezaColor enemigo = (p.Color == C_BLANCO) ? C_NEGRO: C_BLANCO;
        int pasoC = (toC > fromC) ? 1: -1;
        if(esCasillaAtacada(juego,fromR,fromC,enemigo) || esCasillaAtacada(juego,fromR,fromC+pasoC,enemigo) ){
            return false;
        }
    }

    JuegoAjedrez sim = *juego;
    aplicarMov(&sim, fromR, fromC, toR,toC);
    return !estaReyEnjaque(&sim, p.Color);

}

bool hacerMovimiento(JuegoAjedrez *juego, int fromR, int fromC, int toR, int toC){
    if (!esMovLegal(juego, fromR, fromC, toR, toC)) return false;

    char san[10] = "";
    notacionMov(juego, fromR, fromC, toR, toC, san);

    aplicarMov(juego, fromR, fromC, toR, toC);
    juego->turno = (juego->turno == C_BLANCO) ? C_NEGRO : C_BLANCO;

    bool inCheck = estaReyEnjaque(juego, juego->turno);
    bool canMove = tieneMovLegales(juego);

    if(!canMove){
        juego->resultado = inCheck ? G_JAQUEMATE : G_EMPATE;
    }else{
        juego->resultado = inCheck ? G_JAQUE : G_ENPROGRESO;
    }

    size_t len = strlen(san);
    if(len < 8){
        if(juego->resultado == G_JAQUEMATE) strcat(san, "#");
        else if(juego->resultado == G_JAQUE) strcat(san, "+");
    }
    if(juego->numMovs < MAX_MOVS){
        strcpy(juego->historial[juego->numMovs], san);
        juego->numMovs++;
    }

    return true;

}

void obtenerMovLegales(JuegoAjedrez *juego, int r, int c, bool espaciosValidos[8][8]){
    memset(espaciosValidos, 0 , sizeof(bool)*64);
    if(!estaEnRango(r,c) || juego->tablero[r][c].Color != juego->turno) return;

    for(int tr = 0; tr < 8; tr++){
        for(int tc = 0; tc < 8; tc++){
            espaciosValidos[tr][tc] = esMovLegal(juego,r,c,tr,tc);
        }
    }

}

bool tieneMovLegales(JuegoAjedrez *juego) {
    for(int r = 0; r < 8; r++){
        for(int c = 0; c < 8; c++){

            if(juego->tablero[r][c].Color == juego->turno){
                for(int tr = 0; tr < 8; tr++){
                    for(int tc = 0; tc < 8; tc++){
                        if(esMovLegal(juego, r, c, tr, tc)) return true;
                    }
                }
            }

        }
    }
    return false;
}

void generarPGN(JuegoAjedrez *juego, char *salida, size_t tam){
    size_t off = 0;
    salida[0] = '\0';
    for(int i = 0; i < juego->numMovs && off < tam; i++){
        if(i % 2 == 0) off += snprintf(salida + off, tam - off, "%d. ", i / 2 + 1);
        off += snprintf(salida + off, tam - off, "%s ", juego->historial[i]);
    }
    if(off < tam) snprintf(salida + off, tam - off, "%s", resultadoPGN(juego));
}

char* resultadoPGN(JuegoAjedrez *juego){
    if(juego->resultado == G_JAQUEMATE) return (juego->turno == C_BLANCO) ? "0-1" : "1-0";
    if(juego->resultado == G_EMPATE) return "1/2-1/2";
    return "*";
}

void notacionMov(JuegoAjedrez *j, int fR, int fC, int tR, int tC, char *out){
    Pieza p = j->tablero[fR][fC];

    if(p.tipo == P_KING && abs(tC - fC) == 2){
        strcpy(out, tC > fC ? "O-O" : "O-O-O");
        return;
    }

    bool captura = j->tablero[tR][tC].tipo != P_NINGUNA || (p.tipo == P_PAWN && fC != tC); 
    int i = 0;

    if(p.tipo == P_PAWN){
        if(captura) out[i++] = 'a' + fC;
    } else {
        out[i++] = "?PNBRQK"[p.tipo];

        
        bool ambiguo = false, mismaCol = false, mismaFila = false;
        for(int r = 0; r < 8; r++){
            for(int c = 0; c < 8; c++){
                if((r == fR && c == fC)) continue;
                Pieza o = j->tablero[r][c];
                if(o.tipo == p.tipo && o.Color == p.Color && esMovLegal(j, r, c, tR, tC)){
                    ambiguo = true;
                    if(c == fC) mismaCol = true;
                    if(r == fR) mismaFila = true;
                }
            }
        }
        if(ambiguo){
            if(!mismaCol) out[i++] = 'a' + fC;
            else if(!mismaFila) out[i++] = '0' + (8 - fR);
            else { out[i++] = 'a' + fC; out[i++] = '0' + (8 - fR); }
        }
    }

    if(captura) out[i++] = 'x';
    out[i++] = 'a' + tC;
    out[i++] = '0' + (8 - tR);

    if(p.tipo == P_PAWN && (tR == 0 || tR == 7)){   
        out[i++] = '='; out[i++] = 'Q';
    }
    out[i] = '\0';
}