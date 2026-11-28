(ns tetris.core.ruleset.speedlv-nes 
  (:require
    [tetris.core.speedlv :refer [update-level]]))

(defn make [initial-level] {:type :nes :initial-level initial-level})

(defmethod update-level :nes [sys {:keys [speed-level initial-level lines-cleared]}]
  (let [curr-lines (+ (* 10 initial-level) lines-cleared)
        next-level-lines (* (inc speed-level) 10)]
    [(if (>= curr-lines next-level-lines)
       (inc speed-level)
       speed-level)
     sys]))

