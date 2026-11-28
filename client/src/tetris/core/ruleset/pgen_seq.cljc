(ns tetris.core.ruleset.pgen-seq
  (:require
    [tetris.core.piece :as p]
    [tetris.core.ruleset :refer [next-piece]]))

(defn make [] {:type :seq :seq 0})

(defmethod next-piece :seq [{cur :seq :as state}]
  [(p/piece-kinds (mod cur 7))
   (update state :seq inc)])
