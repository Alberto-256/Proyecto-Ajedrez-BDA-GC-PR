package com.albertoypaola;

import com.albertoypaola.db.MongoConnection;

import com.mongodb.client.MongoDatabase;

/**
 * 
 * @author Paola
 */
public class App {
    public static void main( String[] args ) {
        try {
            MongoDatabase db = MongoConnection.getDatabase();
            System.out.println("Conexión OK: " + db.getName());
        } finally {
            MongoConnection.close();
        }
    }
}
