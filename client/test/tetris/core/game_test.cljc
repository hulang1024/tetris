(ns tetris.core.game-test 
  (:require
    [clojure.test :refer [deftest]]
    [tetris.core.game :as game]
    [tetris.core.ruleset.classic :refer [make-classic-ruleset]]
    [tetris.core.ruleset.rotation-nrs]))

(deftest game-test
  (let [state (game/make (make-classic-ruleset 1 1))]
    (-> (game/handle-command state :spawn)
        (game/handle-command :move-left))))
