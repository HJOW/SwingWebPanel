// 로컬 시험 서버에만 SDP와 후보·완료 메시지를 따로 게시한다.
function rtcTrickle(peer, localTestHost) {
    var candidates = [];
    var complete = new Promise(function(resolve) {
        function collect(event) {
            if (event.candidate !== null) {
                var signal = event.candidate.toJSON();
                // 같은 컴퓨터에 둔 릴레이 시험에서만 알려진 숫자 IP를 mDNS 후보의 출발지로 중계한다.
                if (localTestHost && event.candidate.type === 'host' && event.candidate.address.endsWith('.local')) {
                    var parts = signal.candidate.split(' ');
                    parts[4] = localTestHost;
                    signal.candidate = parts.join(' ');
                }
                candidates.push(signal);
            } else {
                peer.removeEventListener('icecandidate', collect);
                candidates.push(null);
                resolve(candidates);
            }
        }
        peer.addEventListener('icecandidate', collect);
    });
    async function publish(path, body) {
        var response = await fetch('/rtc-bus/' + path, {method: 'POST', body: body, cache: 'no-store'});
        if (!response.ok) throw new Error('Signal rejected: ' + path);
    }
    async function wait(path) {
        for (var tries = 0; tries < 100; tries++) {
            var response = await fetch('/rtc-bus/' + path, {cache: 'no-store'});
            var text = await response.text();
            if (text) return text;
            await new Promise(function(resolve) { setTimeout(resolve, 200); });
        }
        throw new Error('Signal timeout: ' + path);
    }
    function withoutCandidates(sdp) {
        return sdp.split('\r\n').filter(function(line) {
            return !line.startsWith('a=candidate:') && line !== 'a=end-of-candidates';
        }).join('\r\n');
    }
    return {
        publishDescription: function(path) {
            return publish(path, withoutCandidates(peer.localDescription.sdp));
        },
        publishCandidates: async function(path) {
            await publish(path, JSON.stringify(await complete));
        },
        readCandidates: async function(path) {
            var signals = JSON.parse(await wait(path));
            for (var i = 0; i < signals.length; i++) {
                await peer.addIceCandidate(signals[i]);
            }
            if (signals.length < 2 || signals[signals.length - 1] !== null
                    || !peer.remoteDescription.sdp.includes('a=candidate:')) {
                throw new Error('Missing candidate or completion: ' + path);
            }
            return signals[0];
        }
    };
}
