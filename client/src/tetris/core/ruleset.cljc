(ns tetris.core.ruleset)

(def PieceGenerator
  [:map [:type :keyword]])
(defmulti next-piece :type)

(defmulti fall-speed :ruleset)
(defmulti soft-drop-speed :ruleset)
(defmulti line-clear-delay :ruleset)
(defmulti lock-delay :ruleset)
