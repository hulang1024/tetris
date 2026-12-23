(ns tetris.scenes.render.gameplay.sound-effect
  (:require
    [tetris.audio :as audio]
    [tetris.core.game :as game]))

(defn handle [game-state]
  (cond
    (game/find-event :game-over game-state)
    (audio/play :effect/fail)

    (game/find-event :line-cleared game-state)
    (let [_event (game/find-event :line-cleared game-state)]
      (audio/play :effect/clear-1)
      (when (> (:combo-count game-state) 1)
        (audio/play (str "sample/bass-"
                         (mod (+ 3 (:combo-count game-state)) 29)))))

    (and (game/find-event :hard-dropped game-state)
         (not (game/find-event :line-clearing game-state)))
    (audio/play :effect/hard-drop)

    (and (game/find-event :locked game-state)
         (not (game/find-event :line-clearing game-state)))
    (audio/play :effect/lock)

    (and (game/find-event :shifted game-state) (:landed? game-state))
    (audio/play :effect/land)

    (game/find-event :landed game-state)
    (audio/play :effect/land)

    (game/find-event :rotated game-state)
    (audio/play :effect/rotate)

    (game/find-event :held game-state)
    (audio/play :effect/hold)))
