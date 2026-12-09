# Karam TV

Appli Android TV légère qui lit les chaînes gratuites de la liste open source iptv-org.

## Installer sur la TV

    chmod +x install.sh
    ./install.sh            # IP par défaut : 192.168.0.195
    ./install.sh 192.168.0.X

Prérequis : JDK 17, Android SDK (platform 34) et Gradle 8.7+ — déjà installés pour CleanYourTV.

## Télécommande

- Liste : OK = regarder, appui long OK = ajouter/retirer des favoris, Retour = revenir aux catégories
- Lecture : ▲ ▼ (ou CH+/CH-) = zapper, OK = afficher le nom de la chaîne, Retour = quitter

## Catégories

Favoris, Maroc, Arabe, Français, Infos, Sport, Films, Enfants, Documentaires, Musique, Toutes.
Les playlists sont mises en cache : la dernière version reste utilisable si internet coupe.
