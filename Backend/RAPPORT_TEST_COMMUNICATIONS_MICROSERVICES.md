# Rapport de test des communications entre microservices

**Projet :** SoukTn — Backend  
**Mode initial des exécutions consignées :** tests manuels réalisés avant la réactivation de Keycloak  
**Date d’exécution :** à compléter  
**Testeur :** à compléter

> Keycloak est maintenant activé sur les routes métier. Pour rejouer un test protégé, ajouter `Authorization: Bearer {{ACCESS_TOKEN}}` ou utiliser **Authorize** dans Swagger. Seuls les routes de signup/login, la santé et la documentation restent publiques. Les résultats historiques ci-dessous ont été obtenus avant cette réactivation et ne valident pas encore l’accès avec jeton.

## 1. Préparation

Démarrer les dépendances nécessaires avant les tests : RabbitMQ, les bases de données utilisées, Config Server, Discovery Server, puis les microservices. Vérifier que RabbitMQ est accessible sur `localhost:5672` et que l’interface de gestion répond si elle est activée.

| Service | Port local | Rôle dans ce rapport |
|---|---:|---|
| API Gateway | 8080 | Accès aux routes agrégées |
| User Service | 8081 | Profils et événement `user.registered` |
| Product Service / Catalog | 8082 | Catalogue et stock |
| Order Service | 8083 | Commandes et appels synchrones User/Catalog |
| Payment Service | 8084 | Paiements, factures et remboursements |
| Delivery Service | 8085 | Livraisons et événements de suivi |
| Dispute Service | 8086 | Litiges, contrôles synchrones et saga de remboursement |
| Notification Service | 8087 | Notifications persistées et recherche par destinataire |

Les exemples utilisent les ports directs pour faciliter le diagnostic. Si la route correspondante est exposée par la Gateway, remplacer le port du service par `8080`. Les appels ci-dessous n’ajoutent pas d’en-tête `Authorization` dans le mode de test actuel.

### Données de test à noter

- `{{USER_ID}}` : identifiant retourné par `POST /api/users`.
- `{{PRODUCT_ID}}` : identifiant d’un produit existant avec stock suffisant.
- `{{ORDER_ID}}`, `{{PAYMENT_ID}}`, `{{DELIVERY_ID}}`, `{{DISPUTE_ID}}` : identifiants retournés par les créations.
- `{{RECIPIENT_ID}}` : généralement `{{USER_ID}}` pour les notifications liées à l’utilisateur.
- Garder une capture des réponses JSON et des vues RabbitMQ utiles (queue, messages Ready/Unacked, consommateurs).

## 2. Scénarios de communication synchrone

### SYN-01 — Notification Service appelle User Service pour charger un profil

**Communication vérifiée :** Notification Service → User Service (OpenFeign / HTTP synchrone).

1. Créer ou sélectionner un profil existant dans User Service et noter son ID.
2. Appeler `GET http://localhost:8087/api/notifications/recipients/{{USER_ID}}`.

**Résultat attendu :** réponse `200`; les champs du profil proviennent du User Service et l’ID correspond à `{{USER_ID}}`. En cas d’ID inexistant, le service doit retourner `404`.

**Résultat observé le 18/12/2026 :** ✅ `200`; Notification Service a retourné le profil `74daa3fa-8667-47b7-8250-65528e64a369` depuis User Service.

**Statut :** ☑ Réussi ☐ Échoué — **ID utilisé :** `74daa3fa-8667-47b7-8250-65528e64a369`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture SYN-01 (requête et réponse Swagger/Postman). -->

### SYN-02 — Order Service vérifie l’utilisateur et le produit lors de la création d’une commande

**Communication vérifiée :** Order Service → User Service et Product Service (OpenFeign / HTTP synchrone).

Utiliser un `userId` existant et un produit existant. Exemple basé sur `order-requests.http` :

```http
POST http://localhost:8083/api/orders
Content-Type: application/json

{
  "orderNumber": "ORD-SYNC-001",
  "userId": "{{USER_ID}}",
  "shippingAddress": "Tunis",
  "items": [{ "productId": {{PRODUCT_ID}}, "quantity": 1 }]
}
```

**Résultat attendu :** réponse `201` (ou le code de création documenté par le contrôleur), commande persistée, informations/prix produit cohérents avec Catalog. Consulter `GET /api/orders/{{ORDER_ID}}` pour confirmer. Un utilisateur ou produit invalide doit produire une erreur explicite et ne pas créer une commande incohérente.

**Résultat observé le 18/12/2026 :** ✅ création réussie; User Service et Catalog ont répondu, commande `8` créée en `PENDING`, produit `1`, quantité `1`, total `12.00 TND`. Cette création a également publié `order.created`.

**Statut :** ☑ Réussi ☐ Échoué — **ID commande :** `8`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture SYN-02 (création et lecture de la commande). -->

### SYN-03 — Dispute Service vérifie une commande, un paiement et une livraison

**Communication vérifiée :** Dispute Service → Order, Payment et Delivery (OpenFeign / HTTP synchrone).

Préparer une commande existante, son paiement et sa livraison. Créer un litige correspondant aux données de cette commande :

```http
POST http://localhost:8086/api/disputes
Content-Type: application/json

{
  "orderId": {{ORDER_ID}},
  "customerId": "{{USER_ID}}",
  "vendorId": 2,
  "reason": "Colis non reçu — test de communication",
  "reasonType": "NOT_RECEIVED",
  "claimedAmount": 10
}
```

**Résultat attendu :** création du litige si les données distantes sont cohérentes. Une commande inexistante doit être rejetée (`404` attendu par les scénarios du projet); un montant supérieur au montant de commande doit être rejeté (`400`). Ces cas négatifs vérifient aussi que les réponses des services appelés sont interprétées correctement.

**Résultat observé le 18/12/2026 :** ✅ création du litige `1` validée après appels Order et Delivery; la résolution acceptée a également récupéré la commande et le paiement via les appels synchrones Order/Payment.

**Statut :** ☑ Réussi ☐ Échoué — **ID litige vérifié :** `1`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture SYN-03 (appel de création et réponse du litige). -->

### SYN-04 — Vérification des routes via Gateway

**Communication vérifiée :** client → API Gateway → microservice ciblé.

Répéter une lecture réussie par la Gateway, par exemple :

```http
GET http://localhost:8080/api/orders/{{ORDER_ID}}
GET http://localhost:8080/api/payments/order/{{ORDER_ID}}
GET http://localhost:8080/api/deliveries/order/{{ORDER_ID}}
```

**Résultat attendu :** même ressource que par le port direct, sans erreur de routage. Une route qui répond en direct mais pas via `8080` indique un problème de route Gateway ou de Discovery.

**Résultat observé le 18/12/2026 :** ✅ `200` pour les routes Gateway Order `3`, Payment de commande `3` et Delivery de commande `3`.

**Statut :** ☑ Réussi ☐ Échoué — **Routes vérifiées :** Order, Payment, Delivery

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture SYN-04 (route Gateway et réponse). -->

## 3. Scénarios de communication asynchrone (RabbitMQ)

Pour chaque scénario, vérifier les deux côtés : le producteur publie l’événement, puis la queue du consommateur le traite. Dans RabbitMQ Management, contrôler l’exchange, la routing key, la queue, le nombre de consommateurs et le retour de `Ready` à `0`. Consulter également les logs du producteur et du consommateur.

### ASYNC-01 — Création d’un profil → notification de bienvenue

**Flux :** User Service → exchange `marketplace.events`, routing key `user.registered` → queue `user.registered.queue` → Notification Service.

```http
POST http://localhost:8081/api/users
Content-Type: application/json

{
  "first_name": "Amira",
  "last_name": "Test",
  "email": "amira.test.{{UNIQUE}}@example.com",
  "phone": "+21620000001"
}
```

**Résultat attendu :** User Service retourne `201` et un ID. Après traitement RabbitMQ, vérifier `GET http://localhost:8087/api/notifications?recipientId={{USER_ID}}` : une notification liée au nouvel utilisateur apparaît. Dans RabbitMQ, `user.registered.queue` a un consommateur et le message est acquitté. Utiliser `POST /api/users/signup` pour créer un compte client (route publique qui crée aussi le compte Keycloak), ou `POST /api/users` avec un jeton ADMIN.

**Statut :** ☐ Réussi ☐ Échoué — **ID utilisateur :** `____________`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-01 (création, notification et queue RabbitMQ). -->

### ASYNC-02 — Commande créée → paiement PENDING et facture DRAFT

**Flux :** Order Service publie `order.created` après le commit → queues `payment.order-created` (Payment Service) et `notification.marketplace.events` (Notification Service).

Créer une commande avec SYN-02, puis noter `{{ORDER_ID}}` :

```http
GET http://localhost:8084/api/payments/order/{{ORDER_ID}}
GET http://localhost:8087/api/notifications?recipientId={{USER_ID}}
```

**Résultat attendu :** Payment Service crée automatiquement un paiement `PENDING` et une facture `DRAFT`, avec le montant et les lignes de la commande. La notification de commande est visible après consommation. Le traitement est asynchrone : actualiser les lectures après quelques secondes si nécessaire.

**Statut :** ☐ Réussi ☐ Échoué — **Paiement :** `____________`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-02 (commande, paiement/facture, queue). -->

### ASYNC-03 — Paiement COMPLETED → commande confirmée, livraison créée et stock décrémenté

**Flux :** Payment Service publie `payment.completed` → Order Service, Delivery Service, Product Service et Notification Service.

1. Relever le paiement créé en ASYNC-02.
2. Déclencher le statut payé : `PATCH http://localhost:8084/api/payments/{{PAYMENT_ID}}/status?status=COMPLETED`.
3. Relire `GET /api/orders/{{ORDER_ID}}`, `GET /api/deliveries/order/{{ORDER_ID}}` sur `8085`, le produit sur `8082`, et les notifications de `{{USER_ID}}` sur `8087`.

**Résultat attendu :** commande `CONFIRMED`; livraison créée avec statut initial `PENDING`; stock diminué de la quantité commandée une seule fois; notification de paiement/livraison reçue. Rejouer la vérification sans republier l’événement : le stock ne doit pas être décrémenté à nouveau.

**Statut :** ☐ Réussi ☐ Échoué — **Stock avant/après :** `____________ / ____________`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-03 (statut paiement, commande, livraison, stock et queue). -->

### ASYNC-04 — Paiement FAILED → commande annulée et notification

**Flux :** Payment Service publie `payment.failed` → Order Service et Notification Service.

Utiliser une nouvelle commande et un nouveau paiement `PENDING`, puis déclencher `PATCH http://localhost:8084/api/payments/{{PAYMENT_ID}}/status?status=FAILED`.

**Résultat attendu :** commande passe de `PENDING` à `CANCELLED`; notification d’échec visible pour le destinataire; le message est consommé par les queues configurées.

**Statut :** ☐ Réussi ☐ Échoué — **ID commande :** `____________`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-04 (paiement échoué, commande et notification). -->

### ASYNC-05 — Annulation de commande → paiement et facture annulés

**Flux :** Order Service publie `order.cancelled` après le commit → queue `payment.order-cancelled`.

Créer une nouvelle commande qui a un paiement `PENDING`, puis appeler `PATCH http://localhost:8083/api/orders/{{ORDER_ID}}/cancel`.

**Résultat attendu :** le paiement correspondant passe à `CANCELLED` et sa facture à `CANCELLED`. Un paiement déjà `COMPLETED` ne doit pas être annulé par ce consommateur. Vérifier `GET /api/payments/order/{{ORDER_ID}}` après consommation.

**Statut :** ☐ Réussi ☐ Échoué — **ID commande :** `____________`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-05 (annulation, paiement/facture et queue). -->

### ASYNC-06 — Changement de statut livraison → commande, litige et notification mis à jour

**Flux :** Delivery Service publie `delivery.status.changed` → Order Service, Dispute Service et Notification Service.

Sur une commande `CONFIRMED` disposant d’une livraison, modifier le statut via l’API de Delivery Service. Exemple :

```http
PATCH http://localhost:8085/api/deliveries/{{DELIVERY_ID}}/status?status=DELIVERED&location=Tunis&notes=Test
```

Puis relire la commande, `GET /api/deliveries/{{DELIVERY_ID}}/tracking-events`, les notifications du destinataire et le litige associé si un litige `NOT_RECEIVED` est ouvert.

**Résultat attendu :** suivi de livraison ajouté; commande passe à `SHIPPED` puis `DELIVERED` selon les transitions du listener; le litige `NOT_RECEIVED` est mis à jour selon la règle du service (par exemple `UNDER_REVIEW` après `DELIVERED`); notification de livraison créée.

**Statut :** ☐ Réussi ☐ Échoué — **Statuts observés :** `____________`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-06 (statuts et queue delivery.exchange). -->

### ASYNC-07 — Litige ouvert → paiement gelé et notifications diffusées

**Flux :** Dispute Service publie `dispute.opened` sur `dispute.exchange` → Payment Service et Notification Service.

Créer un litige valide avec `POST http://localhost:8086/api/disputes`, puis vérifier :

```http
GET http://localhost:8084/api/payments/holds
GET http://localhost:8087/api/notifications?recipientId={{USER_ID}}
GET http://localhost:8086/api/disputes/{{DISPUTE_ID}}/notifications
```

**Résultat attendu :** paiement de la commande placé en hold/gel; notification associée au litige visible pour les destinataires; `eventId` unique visible dans les logs ou le message RabbitMQ.

**Résultat observé le 18/12/2026 :** ✅ Réussi. Litige `1` créé sur la commande `3`; hold `1` actif sur le paiement `7`; notifications visibles dans Notification Service et dans l’historique du litige. Le litige a ensuite été résolu pendant ASYNC-08, donc le hold est maintenant relâché.

**Statut :** ☑ Réussi ☐ Échoué — **ID litige :** `1`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-07 (litige, hold, notification et queues dispute). -->

### ASYNC-08 — Litige résolu et remboursement → saga Payment → Dispute

**Flux :** Dispute publie `refund.requested` → Payment Service exécute le remboursement et publie `refund.completed` ou `refund.failed` → Dispute Service met à jour le litige.

Résoudre un litige accepté :

```http
POST http://localhost:8086/api/disputes/{{DISPUTE_ID}}/resolve?accepted=true
GET  http://localhost:8084/api/refunds/dispute/{{DISPUTE_ID}}
GET  http://localhost:8086/api/disputes/{{DISPUTE_ID}}
```

**Résultat attendu :** un remboursement est créé si le paiement est remboursable; Payment publie une réponse de saga; Dispute reçoit la réponse et enregistre le remboursement / ferme le litige. Vérifier également la notification `REFUND_COMPLETED` ou `REFUND_FAILED`. Le résultat peut être un échec métier si les préconditions de remboursement ne sont pas remplies : dans ce cas, la réponse d’échec doit quand même revenir à Dispute.

**Résultat observé le 18/12/2026 :** ✅ Saga réussie pour le litige `1` : remboursement `5` de `5.00`, statut `COMPLETED`; litige passé à `RESOLVED`; hold relâché. Les notifications de remboursement et de résolution sont apparues. **Anomalie observée :** deux notifications `RESOLVED` similaires ont été créées pour le destinataire; à vérifier si ce doublon est voulu.

**Statut :** ☑ Réussi ☐ Échoué — **Remboursement :** `5`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-08 (queues refund, remboursement et litige final). -->

### ASYNC-09 — Retour pour produit défectueux → enlèvement de retour et commande retournée

**Flux :** résolution acceptée d’un litige `DEFECTIVE` → événement de clôture → Delivery Service et Order Service.

Créer un litige `DEFECTIVE` lié à une commande complète, puis le résoudre avec `accepted=true`. Vérifier la liste des livraisons de la commande et la commande elle-même.

**Résultat attendu :** Delivery crée un enlèvement de retour associé au litige; Order passe à `RETURNED` pour un retour de commande complète. Pour un litige concernant un seul article, ne pas attendre le passage de toute la commande à `RETURNED`.

**Résultat observé le 18/12/2026 :** ✅ Réussi pour le litige `2` et la commande `4` : remboursement `6` terminé; Order est passé à `RETURNED`; Delivery a créé l’enlèvement `5` avec `returnForDisputeId=2` et statut initial `PENDING`.

**Statut :** ☑ Réussi ☐ Échoué — **ID retour :** `5`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-09 (résolution, enlèvement et statut de commande). -->

### ASYNC-10 — Reprise d’un message après arrêt du consommateur

**Flux :** validation de la durabilité d’une queue RabbitMQ.

1. Arrêter uniquement Product Service.
2. Faire compléter le paiement d’une commande contenant un produit dont le stock initial est connu.
3. Dans RabbitMQ, vérifier qu’un message est en attente dans `catalog.payment-completed`.
4. Redémarrer Product Service et relire le stock.

**Résultat attendu :** le message reste disponible pendant l’arrêt du consommateur, puis est traité au redémarrage; stock décrémenté une seule fois grâce à l’idempotence `eventId`.

**Résultat observé le 18/12/2026 :** ✅ Réussi. Product Service était arrêté; après paiement COMPLETED de la commande `8` (paiement `12`), la queue `catalog.payment-completed` contenait `1` message Ready et `0` consommateur. Au redémarrage de Product Service, le message a été acquitté; le log indique stock produit `1` de `83` à `82`; la queue est revenue à `0` Ready avec `1` consommateur.

**Statut :** ☑ Réussi ☐ Échoué — **Messages Ready avant/après :** `1 / 0`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-10 (queue pendant arrêt, puis stock après reprise). -->

### ASYNC-11 — Réponse du vendeur → statut du litige et notifications

**Flux :** action du vendeur dans Dispute Service → événement de changement de statut sur `dispute.exchange` → Notification Service.

Créer un litige `NOT_RECEIVED` valide sur une commande non livrée, puis répondre au nom du `vendorId` associé :

```http
POST http://localhost:8086/api/disputes/{{DISPUTE_ID}}/vendor-response
Content-Type: application/json

{
  "vendorId": {{VENDOR_ID}},
  "message": "Réponse vendeur pour test de communication"
}
```

**Résultat attendu :** le litige passe à `UNDER_REVIEW`, la réponse est enregistrée, et Notification Service crée une notification de changement de statut pour le client. Une seconde réponse vendeur doit être rejetée (`409`).

**Résultat observé le 18/12/2026 :** ✅ Réussi. Litige `3` créé, réponse vendeur enregistrée et statut passé à `UNDER_REVIEW`; notification reçue. Le litige a ensuite été rejeté pour relâcher le hold de test. **Anomalie observée :** les notifications `UNDER_REVIEW` et `REJECTED` apparaissent chacune en double.

**Statut :** ☑ Réussi ☐ Échoué — **ID litige :** `3`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-11 (réponse vendeur, litige et notification). -->

### ASYNC-12 — Livraison FAILED → ouverture automatique d’un litige

**Flux :** Delivery Service publie `delivery.status.changed` → Dispute Service ouvre un litige `NOT_RECEIVED` → Notification Service reçoit `dispute.opened`.

Utiliser une commande `CONFIRMED` qui n’a pas déjà de litige et une livraison `PENDING`, puis appeler :

```http
PATCH http://localhost:8085/api/deliveries/{{DELIVERY_ID}}/status?status=FAILED&location=Tunis&notes=Test
```

**Résultat attendu :** la livraison passe à `FAILED`; Dispute Service crée automatiquement un litige prioritaire `HIGH` de type `NOT_RECEIVED` pour l’article concerné; la notification liée au litige apparaît après consommation RabbitMQ.

**Résultat observé le 18/12/2026 :** ✅ Réussi. Livraison `3` de la commande `6` passée à `FAILED`; Dispute Service a créé le litige automatique `4`, priorité `HIGH`, motif `NOT_RECEIVED`; la notification est arrivée.

**Statut :** ☑ Réussi ☐ Échoué — **ID livraison :** `3` — **ID litige auto :** `4`

**Capture d’écran à insérer sous ce test :**

<!-- Insérer ici la capture ASYNC-12 (livraison FAILED, litige auto et notification). -->

## 4. Contrôles transverses RabbitMQ

- Vérifier que les queues consommées affichent au moins un consommateur lorsque le service correspondant est démarré.
- Vérifier que `Ready` diminue après publication et que `Unacked` revient à `0` après traitement.
- Pour une erreur répétée de traitement, vérifier le routage vers la DLQ définie par le service.
- Pour l’idempotence, répéter une commande de lecture et vérifier qu’elle ne modifie pas l’état; ne republier manuellement un événement qu’en environnement de test et noter son `eventId`.
- En cas de message en attente sans consommateur, contrôler d’abord le nom exact de la queue, l’exchange, la routing key et l’état du listener dans les logs du service consommateur.

**Capture globale RabbitMQ à insérer ici :**

<!-- Insérer ici une capture de RabbitMQ Management montrant exchanges, queues, bindings et consommateurs. -->

## 5. Points à noter pendant l’exécution

- **Keycloak :** les routes métier demandent maintenant un jeton valide. Signup/login restent publics; `POST /api/users` et `GET /api/users` demandent le rôle `ADMIN`; lire, modifier ou supprimer un profil demande d’être son propriétaire ou d’avoir le rôle `ADMIN`.
- **Contexte asynchrone :** certains listeners peuvent déclencher des appels Feign après réception d’un message RabbitMQ, sans requête HTTP ni jeton utilisateur à transmettre. Vérifier ces flux sous sécurité active : ils peuvent nécessiter un compte de service Keycloak.
- **Délais :** les scénarios RabbitMQ ne sont pas instantanés. Après l’appel producteur, attendre brièvement puis relire l’état consommateur; ne pas interpréter une première lecture immédiate comme un échec.
- **Producteur historique :** Product Service contient aussi un producteur vers la queue `productQueue`. Aucun listener correspondant n’a été trouvé dans les sources consultées; ce chemin ne peut pas être validé de bout en bout tant qu’un consommateur n’est pas ajouté ou identifié.

