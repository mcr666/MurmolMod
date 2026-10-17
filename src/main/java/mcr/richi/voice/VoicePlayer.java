package mcr.richi.voice;

import java.io.BufferedInputStream;
import java.io.InputStream;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;

import com.mojang.logging.LogUtils;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

/**
 * 天凤式角色语音播放器（客户端）。
 * <p>
 * 用 jlayer（mp3 解码库，随 mod 打包）直接解码 mp3 → PCM，写入 javax.sound SourceDataLine 播放。
 * 绕开 MC 原生 SoundEngine 仅支持 .ogg 的限制，也规避 javax.sound.sampled 在 mod 类加载器下
 * SPI 未必被发现的隐患。
 * </p>
 * <p>
 * 采用<b>手动解码循环</b>：逐帧 {@code readFrame → decodeFrame → write}，<b>先解码一帧</b>
 * 拿到真实采样率/声道后再开音频行——避免 AdvancedPlayer 在构造器里用未初始化解码器采样率开行而失败。
 * 单通道互斥：新语音事件会中断当前播放；失败改为写日志，便于定位"无文件/下载失败/解码失败"。
 * </p>
 */
public final class VoicePlayer {
	private VoicePlayer() {
	}

	/** 当前播放的停止标志（数组引用稳定，供新播放中断旧播放） */
	private static volatile boolean[] currentStopped;

	/** 播报某角色某事件的语音；无可用音频（文件缺失/未下载）时写日志并跳过 */
	public static void play(String charId, VoiceEvents ev) {
		if (charId == null || charId.isEmpty())
			return;
		InputStream in = VoiceCache.open(charId, ev);
		if (in == null) {
			LogUtils.getLogger().warn("[voice] 无可用语音文件: {} {}（离线内置缺文件或在线未下载成功）",
					charId, ev.act());
			return;
		}
		// 停掉旧播放
		boolean[] prev = currentStopped;
		if (prev != null)
			prev[0] = true;
		boolean[] my = { false };
		currentStopped = my;
		Thread t = new Thread(() -> run(in, my), "murmol-voice-play");
		t.setDaemon(true);
		t.start();
	}

	private static void run(InputStream in, boolean[] stopped) {
		Bitstream bitstream = null;
		SourceDataLine line = null;
		try {
			bitstream = new Bitstream(new BufferedInputStream(in, 8192));
			Decoder decoder = new Decoder();
			for (;;) {
				Header header = bitstream.readFrame();
				if (header == null)
					break;
				SampleBuffer output = (SampleBuffer) decoder.decodeFrame(header, bitstream);
				if (line == null) {
					// 已解码一帧，采样率/声道此刻有效
					float freq = decoder.getOutputFrequency();
					int channels = decoder.getOutputChannels();
					if (freq <= 0)
						freq = 44100;
					if (channels <= 0)
						channels = 2;
					AudioFormat fmt = new AudioFormat(freq, 16, channels, true, false);
					line = (SourceDataLine) AudioSystem.getLine(
							new DataLine.Info(SourceDataLine.class, fmt));
					line.open(fmt);
					line.start();
				}
				if (!stopped[0] && currentStopped == stopped && line != null) {
					short[] samples = output.getBuffer();
					int len = output.getBufferLength();
					if (len > 0)
						line.write(toBytes(samples, 0, len), 0, len * 2);
				}
				bitstream.closeFrame();
				if (stopped[0] || currentStopped != stopped)
					break;
			}
			if (line != null)
				line.drain();
		} catch (Throwable e) {
			LogUtils.getLogger().warn("[voice] 播放失败: {}", e.toString());
		} finally {
			if (line != null) {
				line.stop();
				line.flush();
				line.close();
			}
			if (bitstream != null) {
				try {
					bitstream.close();
				} catch (Throwable ignored) {
				}
			}
			try {
				in.close();
			} catch (Throwable ignored) {
			}
		}
	}

	/** short[]（PCM 小端有符号）→ byte[]，供 SourceDataLine.write */
	private static byte[] toBytes(short[] s, int off, int len) {
		byte[] b = new byte[len * 2];
		for (int i = 0; i < len; i++) {
			short v = s[off + i];
			b[i * 2] = (byte) (v & 0xFF);
			b[i * 2 + 1] = (byte) ((v >> 8) & 0xFF);
		}
		return b;
	}

	/** 立即停止当前播放（离开牌桌/清场时用） */
	public static void stopAll() {
		boolean[] cur = currentStopped;
		if (cur != null)
			cur[0] = true;
		currentStopped = null;
	}
}
