(ns tetris.core.rs)

(def rotation-systems [:srs :prs :nrs-nes :nrs-game-boy :nrs-dx])

(def RotationSystem (into [:enum] rotation-systems))

(def ^:const cell-filled true)
(def ^:const cell-empty  false)

(defmulti rotate (fn [state _turn] (:rotation-system state)))

(defmulti shape :rs)

(defn shape->cell-indices [shape]
  (vec (for [[r row] (map-indexed vector shape)
             [c v]   (map-indexed vector row)
             :when (= v cell-filled)]
         [r c])))

(defn cell-indices [piece]
  (shape->cell-indices (shape piece)))

(defn trimed-shape [piece]
  (let [shape (shape piece)]
    (->> (if (= (:kind piece) :o)
           (mapv #(subvec % 1 3) shape)
           shape)
         (filterv #(some true? %)))))
