// SPDX-License-Identifier: MIT
//
// Run one MobileNet v1 inference on the NPU through librknnrt and print the
// runtime and driver versions, the tensors and the top 5 classes. Proves the
// whole path: the BSP's runtime loads, talks to the rknpu driver and gets a
// result back.
//
// librknnrt is dlopen()ed rather than linked: the BSP's rknpu CDI spec mounts
// it into the container, it is not in this container's sysroot.
#include <dlfcn.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "rknn_api.h"

#define DATADIR "/usr/share/rknn-probe"
#define TOPN 5

static __typeof__(rknn_init) *p_init;
static __typeof__(rknn_query) *p_query;
static __typeof__(rknn_inputs_set) *p_inputs_set;
static __typeof__(rknn_run) *p_run;
static __typeof__(rknn_outputs_get) *p_outputs_get;
static __typeof__(rknn_outputs_release) *p_outputs_release;
static __typeof__(rknn_destroy) *p_destroy;

static void *lib;

static void *sym(const char *name)
{
	void *p = dlsym(lib, name);

	if (!p) {
		fprintf(stderr, "rknn-probe: %s: %s\n", name, dlerror());
		exit(2);
	}
	return p;
}

static void *read_file(const char *path, size_t *size)
{
	FILE *f = fopen(path, "rb");
	void *buf = NULL;
	long n;

	if (!f) {
		perror(path);
		return NULL;
	}
	if (fseek(f, 0, SEEK_END) || (n = ftell(f)) <= 0 ||
	    fseek(f, 0, SEEK_SET))
		goto out;
	buf = malloc(n);
	if (buf && fread(buf, 1, n, f) != (size_t)n) {
		free(buf);
		buf = NULL;
	}
	*size = n;
out:
	fclose(f);
	if (!buf)
		fprintf(stderr, "rknn-probe: cannot read %s\n", path);
	return buf;
}

#define NLABELS 1001
static char *labels[NLABELS];

// One "<index>:<name>" per line, as rknn-toolkit2's MobileNet v1 example ships
// them. A missing file only costs the names: the indices still print.
static void load_labels(const char *path)
{
	FILE *f = fopen(path, "r");
	char line[256], *name, *nl;
	unsigned long i;

	if (!f)
		return;
	while (fgets(line, sizeof(line), f)) {
		i = strtoul(line, &name, 10);
		if (*name != ':' || i >= NLABELS)
			continue;
		name++;
		nl = strchr(name, '\n');
		if (nl)
			*nl = '\0';
		free(labels[i]);
		labels[i] = strdup(name);
	}
	fclose(f);
}

static void print_attr(const char *kind, const rknn_tensor_attr *a)
{
	printf("%s %u: %s [", kind, a->index, a->name);
	for (uint32_t i = 0; i < a->n_dims; i++)
		printf(i ? ",%u" : "%u", a->dims[i]);
	printf("] %s %s\n", get_format_string(a->fmt),
	       get_type_string(a->type));
}

int main(int argc, char **argv)
{
	const char *model = argc > 1 ? argv[1] : DATADIR "/mobilenet_v1.rknn";
	const char *image = argc > 2 ? argv[2] : DATADIR "/dog_224x224.rgb";
	rknn_context ctx = 0;
	rknn_sdk_version ver;
	rknn_input_output_num io;
	rknn_tensor_attr in_attr, out_attr;
	rknn_input in;
	rknn_output out;
	size_t img_size;
	void *img;
	float *prob;
	uint32_t n, top[TOPN];
	int ret, rc = 1;

	// stdout is the container console, a pipe: without line buffering the
	// report is lost if anything ends the process before exit() flushes it
	setvbuf(stdout, NULL, _IOLBF, 0);

	lib = dlopen("librknnrt.so", RTLD_NOW);
	if (!lib) {
		fprintf(stderr, "rknn-probe: %s\n", dlerror());
		return 2;
	}
	p_init = sym("rknn_init");
	p_query = sym("rknn_query");
	p_inputs_set = sym("rknn_inputs_set");
	p_run = sym("rknn_run");
	p_outputs_get = sym("rknn_outputs_get");
	p_outputs_release = sym("rknn_outputs_release");
	p_destroy = sym("rknn_destroy");

	img = read_file(image, &img_size);
	if (!img)
		return 1;

	// a size of 0 makes rknn_init read the model from the path
	ret = p_init(&ctx, (void *)model, 0, 0, NULL);
	if (ret != RKNN_SUCC) {
		fprintf(stderr, "rknn-probe: rknn_init %s: %d\n", model, ret);
		return 1;
	}

	ret = p_query(ctx, RKNN_QUERY_SDK_VERSION, &ver, sizeof(ver));
	if (ret != RKNN_SUCC)
		goto fail;
	printf("runtime %s, driver %s\n", ver.api_version, ver.drv_version);

	ret = p_query(ctx, RKNN_QUERY_IN_OUT_NUM, &io, sizeof(io));
	if (ret != RKNN_SUCC)
		goto fail;
	if (io.n_input != 1 || io.n_output != 1) {
		fprintf(stderr, "rknn-probe: expected 1 input and 1 output, got %u and %u\n",
			io.n_input, io.n_output);
		goto out;
	}

	memset(&in_attr, 0, sizeof(in_attr));
	memset(&out_attr, 0, sizeof(out_attr));
	ret = p_query(ctx, RKNN_QUERY_INPUT_ATTR, &in_attr, sizeof(in_attr));
	if (ret != RKNN_SUCC)
		goto fail;
	ret = p_query(ctx, RKNN_QUERY_OUTPUT_ATTR, &out_attr, sizeof(out_attr));
	if (ret != RKNN_SUCC)
		goto fail;
	print_attr("input", &in_attr);
	print_attr("output", &out_attr);

	// the image is raw RGB at the model's NHWC input size
	if (img_size != (size_t)in_attr.n_elems) {
		fprintf(stderr, "rknn-probe: %s is %zu bytes, the input takes %u\n",
			image, img_size, in_attr.n_elems);
		goto out;
	}

	memset(&in, 0, sizeof(in));
	in.index = 0;
	in.buf = img;
	in.size = img_size;
	in.type = RKNN_TENSOR_UINT8;
	in.fmt = RKNN_TENSOR_NHWC;
	ret = p_inputs_set(ctx, 1, &in);
	if (ret != RKNN_SUCC)
		goto fail;

	ret = p_run(ctx, NULL);
	if (ret != RKNN_SUCC)
		goto fail;

	memset(&out, 0, sizeof(out));
	out.want_float = 1;
	ret = p_outputs_get(ctx, 1, &out, NULL);
	if (ret != RKNN_SUCC)
		goto fail;

	prob = out.buf;
	n = out.size / sizeof(float);
	for (uint32_t i = 0; i < n; i++) {
		if (!isfinite(prob[i])) {
			fprintf(stderr, "rknn-probe: output %u is not finite\n", i);
			p_outputs_release(ctx, 1, &out);
			goto out;
		}
	}

	// MobileNet v1 from TFLite: 1001 classes, 0 is background
	load_labels(DATADIR "/labels.txt");
	printf("top %d:\n", TOPN);
	for (uint32_t k = 0; k < TOPN && k < n; k++) {
		int best = -1;

		for (uint32_t i = 0; i < n; i++) {
			int taken = 0;

			for (uint32_t j = 0; j < k; j++)
				taken |= top[j] == i;
			if (!taken && (best < 0 || prob[i] > prob[best]))
				best = i;
		}
		top[k] = best;
		printf("  %4u %.4f %s\n", top[k], prob[top[k]],
		       top[k] < NLABELS && labels[top[k]] ? labels[top[k]] : "");
	}
	p_outputs_release(ctx, 1, &out);
	rc = 0;
	goto out;

fail:
	fprintf(stderr, "rknn-probe: rknn call failed: %d\n", ret);
out:
	p_destroy(ctx);
	free(img);
	return rc;
}
