(ns tetris.core.scoring)

(def ScoringSystem
  [:map [:type :keyword]])

(defmulti action-score (fn [sys _game-state _action] (:type sys)))
