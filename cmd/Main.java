package cmd;
//P3VA Unpacker by ViveTheJoestar
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.Arrays;
public class Main {
	private static final byte[] VAGp = { 0x56, 0x41, 0x47, 0x70 };
	private static final byte[] P3VA = { 0x50, 0x33, 0x56, 0x41 };
	private static int getHeaderAddr(RandomAccessFile pak) throws IOException {
		byte[] input = new byte[4];
		//for performance reasons, only the first quarter of the file is read
		int finalPos = -1, sampleSize = (int) pak.length() / 4;
		byte[] sample = new byte[sampleSize];
		pak.read(sample);
		for (int pos = 0; pos < sampleSize; pos += 4) {
			System.arraycopy(sample, pos, input, 0, 4);
			if (Arrays.equals(input, P3VA)) {
				finalPos = pos;
				break;
			}
		}
		return finalPos;
	}
	private static int exportVags(Path out, RandomAccessFile pak, int addr) throws IOException {
		if (addr < 0) return -1;
		pak.seek(4);
		int startVagData = pak.readInt() * 4;
		pak.seek(addr + 4);
		String folderName = out.toFile().getName();
		int sizeHeaderRemains = pak.readInt();
		int sizeIndexData = sizeHeaderRemains - 24;
		int numVags = sizeIndexData / 16;
		if (numVags > 0) System.out.println("Exporting VAG files to the " + folderName + " folder...");
		//store important VAG info
		int[] vagPos = new int[numVags];
		int[] vagFreq = new int[numVags];
		int[] vagSize = new int[numVags];
		//get said info from index data and use it to write the VAG
		for (int vagCnt = 0; vagCnt < numVags; vagCnt++) {
			pak.seek(addr + 32 + (16 * vagCnt));
			vagPos[vagCnt] = pak.readInt();
			vagFreq[vagCnt] = pak.readInt();
			vagSize[vagCnt] = pak.readInt();
			byte[] vagBytes = new byte[vagSize[vagCnt]];
			pak.seek(startVagData + vagPos[vagCnt]);
			pak.read(vagBytes);
			//add zeroes before file name based on the number of VAGs
			int currNumDigits = getNumDigits(vagCnt), maxNumDigits = getNumDigits(numVags);
			if (vagCnt == 0) currNumDigits++;
			String vagName = "", zeroes = "";
			for (int d = 0; d < maxNumDigits - currNumDigits; d++) zeroes += "0";
			vagName = folderName.replace("ps3", "sfx_") + zeroes + vagCnt + ".vag";
			//write header info (useful for Awave Studio and Sparking Studio)
			RandomAccessFile vag = new RandomAccessFile(out.resolve(vagName).toString(), "rw");
			vag.seek(0);
			vag.write(VAGp);
			vag.writeInt(3);
			vag.writeInt(0);
			vag.writeInt(vagSize[vagCnt] - 16);
			vag.writeInt(vagFreq[vagCnt]);
			vag.write(new byte[12]);
			byte[] vagNameBytes = ("vag" + vagCnt).getBytes();
			vag.write(vagNameBytes);
			vag.write(new byte[16 - vagNameBytes.length]);
			//write the actual VAG data
			vag.write(vagBytes);
			vag.seek(vag.length() - 16);
			//change first couple of bytes for the footer to 07 00 (instead of 00 07)
			vag.writeShort(1792);
			vag.close();
		}
		return numVags;
	}
	public static int getNumDigits(int num) {
		int cnt = 1;
		while (num != 0) {
			num /= 10;
			cnt++;
		}
		return cnt;
	}
	public static void main(String[] args) {
		String helpText ="USAGE: java -jar p3va-unpack.jar \"path/to/folder/with/paks\"";
		File[] pakFiles = null;
		//check for arguments
		if (args.length > 0) {
			if (args[0].equals("-h")) System.out.println(helpText);
			else {
				File tmp = new File(args[0]);
				if (tmp.isDirectory()) {
					File[] tmpFiles = tmp.listFiles((dir, name) -> (name.toLowerCase().endsWith("_ps3.pak")));
					if (tmpFiles.length > 0) pakFiles = tmpFiles;
					else System.out.println("ERROR: Directory does NOT contain PS3 PAK files!");
				}
				else System.out.println("ERROR: Directory does NOT point to a file!");
			}
		}
		else {
			System.out.println(helpText);
			System.exit(0);
		}
		//proceed with the rest
		if (pakFiles != null && pakFiles.length > 0) {
			try {
				int totalVags = 0;
				long start = System.currentTimeMillis();
				RandomAccessFile[] ps3Paks = new RandomAccessFile[pakFiles.length];
				Path parent = pakFiles[0].toPath().getParent();
				for (int pakCnt = 0; pakCnt < ps3Paks.length; pakCnt++) {
					ps3Paks[pakCnt] = new RandomAccessFile(pakFiles[pakCnt], "r");
					Path out = parent.resolve(pakFiles[pakCnt].getName().replace(".pak", ""));
					File folder = out.toFile();
					folder.mkdir();
					int numVags = exportVags(out, ps3Paks[pakCnt], getHeaderAddr(ps3Paks[pakCnt]));
					if (numVags < 1) {
						System.out.println("WARNING: No VAGs were found in " + pakFiles[pakCnt].getName() + "!");
						folder.delete();
					}
					else totalVags += numVags;
				}
				long end = System.currentTimeMillis();
				double time = (end-start) / 1000.0;
				System.out.println(totalVags + " VAG files from " + pakFiles.length + " PAK files " + "extracted in: " + time + " s");
			}
			catch (IOException e) {
				e.printStackTrace();
			}
		}
	}
}