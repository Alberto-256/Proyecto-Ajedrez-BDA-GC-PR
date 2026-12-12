#include "raylib.h"
#include "MotorJuego.h"
#include <stdio.h>
#include <string.h>


#define URL_STAT "http://"
typedef enum {
    MENU,
    GAMEPLAY,
    LOGIN
}Screens;

#define MAX_INPUT_LEN 64

typedef enum {
    FIELD_NONE = -1,
    FIELD_EMAIL = 0,
    FIELD_PASSWORD = 1
} ActiveField;

typedef struct {
    Rectangle bounds;
    char text[MAX_INPUT_LEN];
    int length;
    bool isPassword;
    const char *placeholder;
} TextBox;

void TextBoxAppendChar(TextBox *box, int codepoint) {
    // Filtrar caracteres de control y asegurar espacio para '\0'
    if (codepoint >= 32 && codepoint < 127 && box->length < MAX_INPUT_LEN - 1) {
        box->text[box->length++] = (char)codepoint;
        box->text[box->length] = '\0';
    }
}

void TextBoxBackspace(TextBox *box) {
    if (box->length > 0) {
        box->text[--box->length] = '\0';
    }
}

void DrawTextBox(const TextBox *box, bool isActive, double time) {
    Color bg = isActive ? RAYWHITE : (Color){235, 238, 242, 255};
    Color border = isActive ? BLUE : GRAY;

    DrawRectangleRec(box->bounds, bg);
    DrawRectangleLinesEx(box->bounds, isActive ? 2.0f : 1.0f, border);

    char displayText[MAX_INPUT_LEN];
    if (box->length == 0) {
        DrawText(box->placeholder, (int)box->bounds.x + 10, (int)box->bounds.y + 12, 18, DARKGRAY);
    } else {
        if (box->isPassword) {
            int count = box->length < MAX_INPUT_LEN - 1 ? box->length : MAX_INPUT_LEN - 1;
            for (int i = 0; i < count; i++) displayText[i] = '*';
            displayText[count] = '\0';
        } else {
            strcpy(displayText, box->text);
        }
        DrawText(displayText, (int)box->bounds.x + 10, (int)box->bounds.y + 12, 20, BLACK);
    }

    // Cursor parpadeante en el campo activo
    if (isActive && ((int)(time * 2.0) % 2 == 0)) {
        int textWidth = (box->length == 0) ? 0 : MeasureText(displayText, 20);
        int cursorX = (int)box->bounds.x + 10 + textWidth + 2;
        DrawLine(cursorX, (int)box->bounds.y + 9, cursorX, (int)box->bounds.y + (int)box->bounds.height - 9, BLACK);
    }
}

Model pawn ;
Model rook ;
Model knight ;
Model bishop ;
Model queen ;
Model king ;
Model tablero ;

bool getHoveredSquare(Camera3D camara, float tamCas, int *extR, int *extC){
    Ray rayo = GetScreenToWorldRay(GetMousePosition(), camara);
    if(rayo.direction.y == 0) return false;

    float t = -rayo.position.y / rayo.direction.y;
    if(t <0) return false;

    Vector3 hit = {
        rayo.position.x + rayo.direction.x * t,0, rayo.position.z + rayo.direction.z * t
    };

    float mitadTablero = 4 * tamCas;
    int col = (int)((hit.x + mitadTablero) / tamCas);
    int row = (int)((hit.z + mitadTablero) / tamCas);

    if(row >= 0 && row < 8 && col >= 0 && col < 8) {
        *extR = row;
        *extC = col;
        return true;
    }
    return false;
}

void DrawPiecePlaceholder(Pieza p, Vector3 pos) {
    if (p.tipo == P_NINGUNA) return;
    Color c = (p.Color == C_BLANCO) ? RAYWHITE : DARKGRAY;
    Color wire = (p.Color == C_BLANCO) ? GRAY : BLACK;

    switch (p.tipo) {
        case P_PAWN:
            DrawModel(pawn, pos,1,c );
            break;
        case P_ROOK:
            DrawModel(rook, pos,1,c);
            break;
        case P_KNIGHT:
            DrawModel(knight, pos,1,c );
            break;
        case P_BISHOP:
            DrawModel(bishop, pos,1,c );
            break;
        case P_QUEEN:
            DrawModel(queen, pos,1,c );
            break;
        case P_KING:
            DrawModel(king, pos,1,c );
            break;
        default: break;
    }
}

int main(void){
    const int screenWidth = 1280;
    const int screenHeight = 720;

    InitWindow(screenWidth, screenHeight, "Juego Ajedrez");

    Screens curr = MENU;
    JuegoAjedrez juego;
    empezarJuego(&juego);

    int seleccionadoR = -1, seleccionadoC = -1;
    bool objetivoVal[8][8] = {false};

    pawn= LoadModel("Pawn.obj");
    rook= LoadModel("Rook.obj");
    knight= LoadModel("Knight.obj");
    bishop= LoadModel("Bishop.obj");
    queen= LoadModel("Queen.obj");
    king= LoadModel("King.obj");
    tablero = LoadModel("Tablero.obj");
    
    Camera3D camera = { 0 };
    camera.position = (Vector3){ 0.0f, 11.0f, 10.0f };  
    camera.target = (Vector3){ 0.0f, 0.0f, 0.0f };      
    camera.up = (Vector3){ 0.0f, 1.0f, 0.0f };          
    camera.fovy = 45.0f;                                
    camera.projection = CAMERA_PERSPECTIVE;             

    float tamCas = 1.5;
    Rectangle btnPlay = {screenWidth / 2.0f - 120, screenHeight / 2.0f, 240, 55};
    
    Rectangle btnExit = {screenWidth / 2.0f - 120, screenHeight / 2.0f + 75, 240, 55};

    SetTargetFPS(60);               
    

    
    while (!WindowShouldClose()){
        Vector2 mouse = GetMousePosition();

        
        if (curr == MENU) {
            if (IsMouseButtonPressed(MOUSE_BUTTON_LEFT)) {
                if (CheckCollisionPointRec(mouse, btnPlay)) {
                    empezarJuego(&juego);
                    seleccionadoR = -1;
                    seleccionadoC = -1;
                    curr = GAMEPLAY;
                } else if (CheckCollisionPointRec(mouse, btnExit)) {
                    break;
                }
            }
        }else if (curr == GAMEPLAY){
            
            if (IsKeyPressed(KEY_M)) curr = MENU;

            int hoverR = -1, hoverC = -1;
            bool overBoard = getHoveredSquare(camera, tamCas, &hoverR, &hoverC);

            if (IsMouseButtonPressed(MOUSE_BUTTON_LEFT) && overBoard &&
                juego.resultado != G_JAQUEMATE && juego.resultado != G_EMPATE) {

                // Pieza seleccionada y se quiere mover
                if (seleccionadoR != -1 && objetivoVal[hoverR][hoverC]) {
                    hacerMovimiento(&juego, seleccionadoR, seleccionadoC, hoverR, hoverC);
                    seleccionadoR = -1;
                    seleccionadoC = -1;
                    camera.position.z *= -1;
                    
                }else if (juego.tablero[hoverR][hoverC].Color == juego.turno) { //Seleccion de una pieza
                    seleccionadoR = hoverR;
                    seleccionadoC = hoverC;
                    obtenerMovLegales(&juego, seleccionadoR, seleccionadoC, objetivoVal);
                }else { //No seleccionar casilla o pieza valida
                    seleccionadoR = -1;
                    seleccionadoC = -1;
                }
            }
        }else if(curr == LOGIN){
            if (IsMouseButtonPressed(MOUSE_BUTTON_LEFT)) {
                if (CheckCollisionPointRec(mouse, btnPlay)) {
                    empezarJuego(&juego);
                    seleccionadoR = -1;
                    seleccionadoC = -1;
                    curr = GAMEPLAY;
                } else if (CheckCollisionPointRec(mouse, btnExit)) {
                    break;
                }
            }
        }

        
        BeginDrawing();
        ClearBackground((Color){28, 32, 38, 255});

        if (curr == MENU) {
            DrawText("AJEDREZ 3D", screenWidth / 2 - MeasureText("AJEDREZ 3D", 60) / 2, 180, 60, RAYWHITE);

            Color playColor = CheckCollisionPointRec(mouse, btnPlay) ? SKYBLUE : BLUE;
            DrawRectangleRec(btnPlay, playColor);
            DrawText("JUGAR PARTIDA", (int)btnPlay.x + 32, (int)btnPlay.y + 17, 20, WHITE);

            Color exitColor = CheckCollisionPointRec(mouse, btnExit) ? RED : MAROON;
            DrawRectangleRec(btnExit, exitColor);
            DrawText("SALIR", (int)btnExit.x + 88, (int)btnExit.y + 17, 20, WHITE);
        }
        else if (curr == GAMEPLAY) {
            BeginMode3D(camera);

            float offset = 3.5f * tamCas;

            for (int r = 0; r < 8; r++) {
                for (int c = 0; c < 8; c++) {
                    Vector3 tilePos = {c * tamCas - offset, -0.1f, r * tamCas - offset};
                    Color tileColor = ((r + c) % 2 == 0) ? BEIGE : BLACK;

                    // Resaltar casilla seleccionada y destinos legales
                    if (r == seleccionadoR && c == seleccionadoC) {
                        tileColor = GOLD;
                    } else if (seleccionadoR != -1 && objetivoVal[r][c]) {
                        tileColor = (juego.tablero[r][c].tipo != P_NINGUNA) ? RED : LIME;
                    }

                    DrawCube(tilePos, tamCas, 0.2f, tamCas, tileColor);
                    DrawPiecePlaceholder(juego.tablero[r][c], (Vector3){tilePos.x, 0.0f, tilePos.z});
                }
            }

            EndMode3D();

            // HUD superior
            const char *turnText = (juego.turno == C_BLANCO) ? "Turno: BLANCAS" : "Turno: NEGRAS";
            DrawText(turnText, 20, 20, 24, RAYWHITE);
            DrawText("[M] Volver al Menu", 20, 52, 18, LIGHTGRAY);

            if (juego.resultado == G_JAQUE) DrawText("¡JAQUE!", 20, 85, 26, ORANGE);
            if (juego.resultado == G_JAQUEMATE) DrawText("¡JAQUE MATE!", 20, 85, 30, RED);
            if (juego.resultado == G_EMPATE) DrawText("TABLAS POR AHOGADO", 20, 85, 26, YELLOW);
        }

        EndDrawing();
    }

    // De-Initialization
    //--------------------------------------------------------------------------------------
    CloseWindow();        // Close window and OpenGL context
    //--------------------------------------------------------------------------------------

    return 0;
}