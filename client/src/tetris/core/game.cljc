(ns tetris.core.game 
  (:require
    [tetris.core.board :as b :refer [Board Cell]]
    [tetris.core.piece :as p :refer [->piece Piece]]
    [tetris.core.rs :as rs]
    [tetris.core.scoring :as scoring]
    [tetris.core.speedlv :as speedlv]
    [tetris.core.ruleset :as ruleset]))

(def Command
  [:enum
   :spawn
   :fall
   :move-down
   :move-left
   :move-right
   :rotate-cw
   :rotate-ccw
   :rotate-180
   :hard-drop
   :lock
   :clear-lines
   :hold])

(defn event-schema [type & fields]
  [type (into [:map [:type [:= type]]] fields)])

(def Event
  [:multi {:dispatch :type}
   (event-schema :spawned)
   (event-schema :fallen)
   (event-schema :moved-down)
   (event-schema :shifted [:dir :int])
   (event-schema :rotated [:offset [:tuple :int :int]])
   (event-schema :hard-dropped)
   (event-schema :landed)
   (event-schema :shift-blocked [:dir :int])
   (event-schema :locked
                 [:row :int]
                 [:col :int]
                 [:last Piece])
   (event-schema :held
                 [:action [:enum :swap :put]])
   (event-schema :line-clearing
                 [:row-indices [:set :int]])
   (event-schema :line-cleared
                 [:cells [:vector Cell]]
                 [:row-indices [:set :int]])
   (event-schema :game-over)])

(def EventType (into [:enum] (map first (drop 2 Event))))

(def Game
  [:map
   [:rotation-system rs/RotationSystem]
   [:piece-generator ruleset/PieceGenerator]
   [:scoring scoring/ScoringSystem]
   [:speed-level-system speedlv/SpeedLevelSystem]
   [:ghost-enabled? :boolean]
   [:preview-count [:int {:min 1}]]
   [:speed-level [:int {:min 0}]]
   [:board Board]
   [:row :int]
   [:col :int]
   [:current [:maybe Piece]]
   [:hold [:maybe Piece]]
   [:held? :boolean]
   [:next-queue [:seqable Piece]]
   [:next-piece-id [:int {:min 1}]]
   [:lines-cleared [:int {:min 0}]]
   [:combo-count [:int {:min 0}]]
   [:score [:int {:min 0}]]
   [:event-id :int]
   [:events [:vector Event]]])

(defn find-event
  {:malli/schema [:=> [:cat EventType [:sequential Event]] [:maybe Event]]}
  [event-type events]
  (first (filter #(= (:type %) event-type) events)))

(defn emit-event [game event]
  (let [game (update game :event-id inc)
        event (-> (if (keyword? event) {:type event} event)
                  (assoc :id (:event-id game)))]
    (update game :events conj event)))

(defn- ghost-position [board piece row col]
  (loop [row row]
    (if (b/collide? board piece (inc row) col)
      [row col]
      (recur (inc row)))))

(defn ghost
  {:malli/schema [:=> [:cat Game] [:maybe [:map [:row :int] [:col :int]]]]}
  [{:keys [ghost-enabled? board row col current]}]
  (when (and ghost-enabled? current)
    (let [[r c] (ghost-position board current row col)]
      {:row r :col c})))

(defn- blocked? [{:keys [board row col current]} offset-row offset-col]
  {:pre [(some? current)]}
  (let [row (+ row offset-row)
        col (+ col offset-col)]
    (and current (b/collide? board current row col))))

(defn can-move-down?
  {:malli/schema [:=> [:cat Game] :boolean]}
  [game]
  (not (blocked? game 1 0)))

(defn- try-move-down [game event]
  (if (blocked? game 1 0)
    game
    (-> (update game :row inc)
        (emit-event event))))

(defn- try-shift [game dir]
  (if (blocked? game 0 dir)
    (emit-event game {:type :shift-blocked :dir dir})
    (-> (update game :col + dir)
        (emit-event {:type :shifted :dir dir}))))

(defn- try-rotate [game turn]
  {:pre [(some? (:current game))]}
  (if-let [new-game (rs/rotate game turn)]
    (emit-event new-game {:type :rotated
                           :offset [(- (:row new-game) (:row game))
                                    (- (:col new-game) (:col game))]})
    game))

(defn- lock-piece [{:keys [board current row col] :as game}]
  {:pre [(some? current)]}
  (-> (assoc game :board (b/lock-piece board current row col))
      (emit-event {:type :locked
                   :row row
                   :col col
                   :last current})))

(defn- clear-full-rows [{:keys [scoring board] :as game}]
  (let [full-row-indices (b/find-full-row-indices board)
        n (count full-row-indices)
        clear? (pos? n)
        [score-delta scoring]
        (scoring/action-score scoring
                              game
                              (if clear?
                                {:type :clear :lines n}
                                {:type :no-clear}))]
    (-> (if clear?
          (-> game
              (update :lines-cleared + n)
              (emit-event {:type :line-clearing
                           :row-indices full-row-indices}))
          game)
        (update :score + score-delta)
        (assoc :scoring scoring)
        (update :combo-count (if clear? inc (constantly 0))))))

(defn clear-lines [{:keys [speed-level-system board] :as game}]
  (let [full-row-indices (b/find-full-row-indices board)
        [speed-level speed-level-system] (speedlv/update-level speed-level-system game)]
    (-> (assoc game :board (b/clear-rows board full-row-indices))
        (assoc :speed-level speed-level)
        (assoc :speed-level-system speed-level-system)
        (emit-event {:type :line-cleared
                     :line-count (count full-row-indices)
                     :cells (b/find-cells-to-clear board full-row-indices)
                     :row-indices full-row-indices}))))

(defn- check-game-over [{:keys [row] :as game}]
  (if (b/lock-out? row)
    (emit-event game :game-over)
    game))

(defn- top-position [game]
  (assoc game :row 0 :col 3))

(defn- spawn-piece [{:keys [piece-generator rotation-system next-piece-id current]
                     q :next-queue :as game}]
  {:pre [(nil? current)]}
  (-> (let [[piece-type piece-generator] (ruleset/next-piece piece-generator)
            next-piece (->piece next-piece-id piece-type 0 rotation-system)]
        (assoc game
               :current (first q)
               :piece-generator piece-generator
               :held? false
               :next-queue (conj (vec (rest q)) next-piece)
               :next-piece-id (+ next-piece-id (count (rs/cell-indices (first q))))))
      (top-position)
      (emit-event :spawned)))

(defn- try-lock [game]
  {:pre [(some? (:current game))]}
  (if (can-move-down? game)
    game
    (-> game
        lock-piece
        clear-full-rows
        check-game-over
        (assoc :current nil))))

(defn- hard-drop [{:keys [board row col current] :as game}]
  {:pre [(some? current)]}
  (let [[r _] (ghost-position board current row col)]
    (-> (assoc game :row r)
        (emit-event :hard-dropped))))

(defn- hold [{:keys [current held? hold] :as game}]
  {:pre [(some? current)]}
  (if held?
    game
    (if hold
      (-> (assoc game
                 :current hold
                 :hold (p/reset-rotation current)
                 :held? true)
          top-position
          (emit-event {:type :held :action :swap}))
      (-> (assoc game
                 :current nil
                 :hold (p/reset-rotation current))
          (spawn-piece)
          (assoc :held? true)
          (emit-event {:type :held :action :put})))))

(defn- initial-next-queue [{:keys [piece-generator rotation-system
                                   preview-count next-piece-id] :as game}]
  (let [[pieces piece-generator next-piece-id]
        (reduce (fn [[pieces gen next-piece-id] _]
                  (let [[piece-type gen] (ruleset/next-piece gen)
                        piece (->piece next-piece-id piece-type 0 rotation-system)]
                    [(conj pieces piece) gen (+ next-piece-id (count (rs/cell-indices piece)))]))
                [[] piece-generator next-piece-id]
                (range preview-count))]
    (assoc game
           :piece-generator piece-generator
           :next-queue pieces
           :next-piece-id next-piece-id)))

(defn make [{:keys [rotation-system piece-generator scoring speed-level-system
                    ghost-enabled? preview-count speed-level]}]
  {:pre [(some? rotation-system) (some? piece-generator) (some? scoring)
         (some? speed-level-system) (some? speed-level)]}
  (-> {:rotation-system rotation-system
       :piece-generator piece-generator
       :scoring scoring
       :speed-level-system speed-level-system
       :ghost-enabled? ghost-enabled?
       :preview-count (or preview-count 1)
       :board b/empty-board
       :row 0
       :col 0
       :current nil
       :hold nil
       :held? false
       :next-queue []
       :next-piece-id 1
       :lines-cleared 0
       :combo-count 0
       :score 0
       :speed-level speed-level
       :event-id 0
       :events []}
      (initial-next-queue)))

(defn handle-command
  {:malli/schema [:=> [:cat Game Command] Game]}
  [game command]
  (-> (case command
        :fall (try-move-down game :fallen)
        :move-down (try-move-down game :moved-down)
        :move-left (try-shift game -1)
        :move-right (try-shift game 1)
        :rotate-cw (try-rotate game :cw)
        :rotate-ccw (try-rotate game :ccw)
        :rotate-180 (try-rotate game :180)
        :hard-drop (hard-drop game)
        :lock (try-lock game)
        :clear-lines (clear-lines game)
        :spawn (spawn-piece game)
        :hold (hold game)
        game)))
