# SOAPCompteApp

Petit projet Android (Kotlin) qui consomme un service SOAP pour gérer des comptes (liste, création, suppression). Ce README explique comment configurer, compiler, déployer, déboguer et résoudre les erreurs courantes (problèmes de sérialisation SOAP, namespace, trafic HTTP clair).

https://github.com/user-attachments/assets/d189a291-04f3-4d27-870e-432e3a2d0ca5

## Aperçu
- Application Android native (Kotlin) avec une UI basée sur Material Components.
- Utilise ksoap2 (`com.google.code.ksoap2-android:ksoap2-android:3.6.4`) pour communiquer avec un service SOAP local.
- Fichiers importants :
  - `app/src/main/java/ma/projet/soapclient/ws/Service.kt` : client SOAP (URL, NAMESPACE, appels).
  - `app/src/main/res/layout/popup.xml` : layout du dialog d'ajout.
  - `app/src/main/res/xml/network_security_config.xml` : config réseau pour HTTP clair (dev).

## Prérequis
- JDK 11
- Android SDK (compileSdk 36)
- Gradle wrapper (fourni)
- Un émulateur Android ou appareil connecté (adb)
- Serveur SOAP local accessible depuis l'émulateur (ex. sur la machine hôte exposée via `10.0.2.2` pour l'émulateur)

## Commandes utiles (Windows - cmd.exe)
- Construire l'APK (debug) :
```cmd
.\gradlew.bat :app:assembleDebug
```
- Installer l'APK sur l'appareil/emulateur :
```cmd
.\gradlew.bat :app:installDebug
```
- Réinstaller proprement (utile après modification du manifeste ou network config) :
```cmd
.\gradlew.bat :app:uninstallDebug
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

## Configuration réseau (HTTP clair en dev)
Android bloque par défaut le HTTP clair sur SDK récents. Pour autoriser les requêtes HTTP vers l'hôte de développement (émulateur -> machine hôte), le projet contient :

- `app/src/main/res/xml/network_security_config.xml` (autorise `10.0.2.2`).
- `AndroidManifest.xml` contient :
  - `android:usesCleartextTraffic="true"`
  - `android:networkSecurityConfig="@xml/network_security_config"`

Important : après modification du manifeste ou du `network_security_config.xml`, désinstallez puis réinstallez l'APK (commande `uninstallDebug` + `installDebug`) pour que la config prenne effet.

Si vous testez sur un appareil réel, remplacez `10.0.2.2` par l'IP de votre machine hôte (LAN) dans `Service.kt` (URL) et dans `network_security_config.xml` si nécessaire.

## Configurer l'URL et le NAMESPACE SOAP
- Ouvrez `app/src/main/java/ma/projet/soapclient/ws/Service.kt`.
- Paramètres principaux :
  - `URL` : l'endpoint du service SOAP (par défaut `http://10.0.2.2:8082/services/ws`).
  - `NAMESPACE` : namespace attendu par le service. Vérifiez le WSDL/exemples (ex : `http://ws.tp13.example.com/`).

Si vous obtenez une erreur serveur du type :
```
Unexpected wrapper element ... Expected {http://ws.tp13.example.com/}createCompte
```
alors changez la valeur de `NAMESPACE` pour correspondre au namespace attendu (d'après votre WSDL / SoapUI).

## Débogage SOAP — récupérer request/response
Le client a un tag de log `ServiceSOAP`. Pour capturer uniquement les messages utiles (requestDump/responseDump) :

```cmd
adb logcat -v time ServiceSOAP:D *:S > soap_log.txt
```

- Ouvrez l'app, reproduisez l'erreur (ex. appuyez sur AJOUTER).
- Arrêtez la capture (Ctrl+C).
- Ouvrez `soap_log.txt` et copiez-collez la section autour de :
  - `Calling createCompte with soapAction=...`
  - `requestDump=` (XML envoyé)
  - `responseDump=` (XML reçu)
  - `createCompte bodyIn=...` et `createCompte envelope.response=...`

Avec ces dumps je pourrai diagnostiquer précisément : namespace, soapAction, noms/typage des paramètres, et Fault renvoyé par le serveur.

## Erreurs fréquentes et solutions
- "Cannot serialize: 8574.0"
  - Cause : ksoap2 ne sait pas sérialiser le type Double tel quel.
  - Solution : envoyer la valeur sous forme de chaîne formatée ou enregistrer un marshaller compatible (MarshalDouble / MarshalFloat) si disponible. Dans ce projet, `Service.createCompte` formate `solde` avant envoi (ex: envoie `8574` au lieu de `8574.0`).

- "Cleartext HTTP traffic to 10.0.2.2 not permitted"
  - Cause : Android bloque HTTP clair.
  - Solution : ajouter `network_security_config.xml` et `usesCleartextTraffic="true"` dans le manifeste, puis réinstaller l'APK.

- "Unexpected wrapper element ... Expected {namespace}createCompte"
  - Cause : `NAMESPACE` côté client ne correspond pas à celui attendu par le service.
  - Solution : corriger `NAMESPACE` dans `Service.kt` pour correspondre au WSDL du serveur.

- Réponse SOAP non reconnue / Fault
  - Inspecter `responseDump` pour trouver la `faultstring` ou le message d'erreur côté serveur. Adapter le body de la requête (nom/ordre des paramètres) ou corriger le serveur selon le besoin.

## Bonnes pratiques et conseils
- Testez les requêtes SOAP avec SoapUI / Postman (ou un client SOAP) contre le serveur pour connaître exactement le XML attendu (noms de paramètres, namespace, soapAction).
- Pour l’émulateur Android, `10.0.2.2` pointe vers la machine hôte. Pour appareil réel, utilisez l’IP LAN (ex. `192.168.x.y`).
- Si vous changez la structure des layouts ou des thèmes (MaterialComponents vs Material3), rebuild et testez sur plusieurs configurations d'API.

## Structure du projet (raccourci)
```
app/
  src/main/
    java/ma/projet/soapclient/
      MainActivity.kt
      ws/Service.kt
    res/
      layout/
        activity_main.xml
        popup.xml
      xml/
        network_security_config.xml
```

