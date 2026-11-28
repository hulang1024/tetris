(ns tetris.core.speedlv)

(def SpeedLevelSystem
  [:map [:type :keyword]])

(defmulti update-level (fn [sys _game-state] (:type sys)))

(def ^:const frame-ms 16.67)
